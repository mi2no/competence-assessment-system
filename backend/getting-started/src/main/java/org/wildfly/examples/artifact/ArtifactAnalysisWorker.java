package org.wildfly.examples.artifact;

import dev.langchain4j.invocation.InvocationParameters;
import jakarta.annotation.Resource;
import jakarta.enterprise.concurrent.ManagedExecutorService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.Initialized;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.enterprise.inject.literal.NamedLiteral;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import org.apache.commons.io.IOUtils;
import org.hibernate.Hibernate;
import org.wildfly.examples.analysis.Analysis;
import org.wildfly.examples.analysis.AnalysisRepository;
import org.wildfly.examples.analysis.Evidence;
import org.wildfly.examples.competence.Competence;
import org.wildfly.examples.competence.CompetenceIndexer;
import org.wildfly.examples.competence.CompetenceRepository;
import org.wildfly.examples.task.Task;
import org.wildfly.examples.task.TaskAnalysisWorker;
import org.wildfly.examples.task.TaskEndpoint;
import org.wildfly.examples.task.TaskRepository;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

@ApplicationScoped
public class ArtifactAnalysisWorker {
    @Inject
    ArtifactQueueRepository repo;

    @Inject
    CompetenceRepository competenceRepo;

    @Inject
    AnalysisRepository analysisRepo;

    @Inject
    TaskRepository taskRepo;

    @Inject
    ArtifactDescriber describer;

    /** Which {@link CompetenceAssessor} checks the candidates: its {@code @Named} value, "single" or "batch". */
    @Inject
    @ConfigProperty(name = "artifact.assessment", defaultValue = SingleCompetenceAssessor.NAME)
    String assessment;

    @Inject
    @Any
    Instance<CompetenceAssessor> assessors;

    @Inject
    CompetenceIndexer indexer;

    @Resource
    ManagedExecutorService executor;

    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile boolean rerun;
    @Inject
    private ArtifactStorage artifactStorage;

    void onStartup(@Observes @Initialized(ApplicationScoped.class) Object ignored) {
        repo.resetInProgress();
        trigger();
    }

    void onQueued(@Observes(during = TransactionPhase.AFTER_SUCCESS) TaskEndpoint.QueuedArtifact artifact) {
        System.out.println("Queued noticed!");
        trigger();
    }

    public void trigger() {
        rerun = true;
        if (running.compareAndSet(false, true)) {
            executor.submit(this::drain);
        }
    }

    private void drain() {
        try {
            do {
                rerun = false;
                Artifact item;
                while ((item = repo.claimNext()) != null) {
                    try {
                        analyze(item);
                        repo.finish(item.id);
                    } catch (Exception ex) {
                        ex.printStackTrace();
                        repo.fail(item.id);
                    }
                }
            } while (rerun);
        }
        catch (Exception e) {
            e.printStackTrace();
        }
        finally {
            running.set(false);
            if (rerun) trigger();
        }
    }

    static void RRF(List<CompetenceIndexer.Match> matches, Map<Integer, Double> map, double weight) {
        for (int i = 0; i < matches.size(); ++i) {
            double score = map.getOrDefault(matches.get(i).competenceId(), 0.);
            score += weight / (60 + i + 1);
            map.put(matches.get(i).competenceId(), score);
        }
    }

    private void analyze(Artifact item) {
        final int topK = 20;

        final Task task = item.getTask();
        final List<ArtifactStorage.FileInfo> files = artifactStorage.getStructure(item.uuid);
        final InvocationParameters params = InvocationParameters.from(Map.of("uuid", item.uuid));

        final Map<Integer, Double> competenceMap = new HashMap<>();

        final StringBuilder structure = new StringBuilder();
        for (var file : files) structure.append(file.name()).append('\n');

        final String description = describer.describe(task.getDescription(), structure.toString(), params);

        //final List<CompetenceIndexer.Match> fromDescriptionDivided;
        {
            final String[] divided = description.split("\n");

            for (String s : divided) {
                if (s.isBlank()) continue;

                final List<CompetenceIndexer.Match> matches = indexer.search(
                        String.format("""
Instruct:Given an observation about a student's program, retrieve competencies demonstrated by it
Query:%s""",
                                s), topK);

                RRF(matches, competenceMap, 1);
            }

            /*fromDescriptionDivided  = competenceMap.entrySet().stream()
                    .map(e -> new CompetenceIndexer.Match(e.getKey(), "", e.getValue()))
                    .sorted(Comparator.comparingDouble(CompetenceIndexer.Match::score).reversed())
                    .limit(topK).toList();*/

            competenceMap.entrySet().stream()
                    .sorted(Map.Entry.comparingByValue())
                    .limit(competenceMap.size() - topK).forEach(
                            e -> competenceMap.remove(e.getKey())
                    );
        }

        // The score here doesn't actually make any sense
        // so we could use a HashSet instead. But it is used
        // to sort the list when adding to the prompt
        for (var taskComp : taskRepo.initializeCompetencies(task.getId())) {
            final int id = taskComp.getCompetence().id;
            final double prevScore = competenceMap.getOrDefault(id, 0.);

            competenceMap.put(id, Math.max(prevScore, taskComp.getScore()));
        }

        // Candidates, most relevant first
        final List<Competence> candidates = competenceMap.entrySet().stream()
                .sorted(Map.Entry.<Integer, Double>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .map(match -> em.find(Competence.class, match.getKey()))
                .filter(Objects::nonNull)
                .toList();
        candidates.forEach(c -> System.out.println(c.name));

        final StringBuilder solution = new StringBuilder();
        for (var file : files) {
            String content;

            try {
                final var data = artifactStorage.getFile(item.getUuid(), file.name());
                //if (data == null) return "File specified by path doesn't exist";

                try (final InputStream stream = data.stream()) {
                    final byte[] bytes = stream.readNBytes(ArtifactTools.MAX_BYTES + 1);
                    //final boolean truncated = bytes.length > ArtifactTools.MAX_BYTES;

                    content = new String(bytes, 0, Math.min(bytes.length, ArtifactTools.MAX_BYTES), StandardCharsets.UTF_8);
                }
            }
            catch (IOException e) {
                content = "ERROR"; // TODO propper error handling
            }

            solution.append("===").append(file.name()).append("===\n")
                    .append(content).append('\n');
        }

        final Analysis analysis = analysisRepo.create(item, description);

        final List<CompetenceAssessor.Assessment> assessments =
                assessor().assess(candidates, task.getDescription(), solution.toString());

        final Set<Integer> saved = new HashSet<>();
        for (var entry : assessments) {
            if (!entry.demonstrated()) continue;

            if (!competenceMap.containsKey(entry.competenceId())) {
                System.out.printf("Found made-up competence %d\n", entry.competenceId());
                continue;
            }
            if (!saved.add(entry.competenceId())) continue; // assessed twice

            final Competence c = em.find(Competence.class, entry.competenceId());
            analysisRepo.createEvidence(analysis, c, entry.evidence());
        }
    }

    private CompetenceAssessor assessor() {
        final Instance<CompetenceAssessor> selected = assessors.select(NamedLiteral.of(assessment));
        if (!selected.isResolvable())
            throw new IllegalStateException("Unknown artifact.assessment: " + assessment
                    + " (known: " + SingleCompetenceAssessor.NAME + ", " + BatchCompetenceAssessor.NAME + ")");
        return selected.get();
    }
}
