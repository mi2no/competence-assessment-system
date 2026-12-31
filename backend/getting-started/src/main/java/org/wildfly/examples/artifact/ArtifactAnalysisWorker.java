package org.wildfly.examples.artifact;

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
import org.wildfly.examples.competence.retrieval.CandidateRetrieval;
import org.wildfly.examples.competence.retrieval.Candidates;
import org.wildfly.examples.competence.retrieval.RetrievalInput;
import org.wildfly.examples.course.AssessmentCriteria;
import org.wildfly.examples.course.Course;
import org.wildfly.examples.course.CourseRepository;
import org.wildfly.examples.competence.CompetenceRepository;
import org.wildfly.examples.task.Task;
import org.wildfly.examples.task.TaskAnalysisWorker;
import org.wildfly.examples.task.TaskEndpoint;
import org.wildfly.examples.task.TaskRepository;

import java.io.IOException;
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
    CandidateRetrieval retrieval;

    @Inject
    CriterionAnalyzer criterionAnalyzer;

    @Inject
    CourseRepository courseRepo;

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

    private void analyze(Artifact item) throws IOException {
        final Task task = item.getTask();
        // the same text for the describer and the analyzers
        final String solution = artifactStorage.solutionText(item.uuid);
        final String description = describer.describe(task.getDescription(), solution);

        // the solution group of the retriever; the assignment group was retrieved with the task
        final RetrievalInput input = new RetrievalInput(null, null, null, description);
        final Map<Integer, Double> competenceMap = new HashMap<>();
        for (Candidates.Candidate c : retrieval.retriever().retrieve(input).candidates())
            competenceMap.put(c.competenceId(), c.score());

        // joined as the retriever joins its groups: a competence from either is a candidate,
        // with the higher score (used only for the order)
        for (var taskComp : taskRepo.initializeCompetencies(task.getId()))
            competenceMap.merge(taskComp.getCompetence().id, taskComp.getScore(), Math::max);

        // Candidates, most relevant first
        final List<Competence> candidates = competenceMap.entrySet().stream()
                .sorted(Map.Entry.<Integer, Double>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .map(match -> em.find(Competence.class, match.getKey()))
                .filter(Objects::nonNull)
                .toList();
        candidates.forEach(c -> System.out.println(c.name));

        final Analysis analysis = analysisRepo.create(item, description);

        final List<CompetenceAssessor.Assessment> assessments =
                assessor().assess(candidates, task.getDescription(), solution);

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

        checkCriteria(analysis, task, solution);
    }

    /**
     * Every assessment criterion of the task's course that can be judged from an artifact, each in its
     * own request, with no retrieval: a course has few criteria. Saved with the analysis: the ones met,
     * and the ones rejected with a reason. A plain rejection ("none") is not saved.
     */
    private void checkCriteria(Analysis analysis, Task task, String solution) {
        final Course course = courseRepo.getCourse(task.getCourse().getId());
        if (course == null) return; // no criteria for this course

        for (AssessmentCriteria criteria : course.getAssessmentCriteria()) {
            if (!criteria.isArtifact()) continue;
            try {
                final CriterionAnalyzer.Verdict verdict =
                        criterionAnalyzer.analyze(task.getDescription(), solution, criteria.getCriterion());
                if (verdict == null) {
                    System.out.printf("Criterion %d: no answer (fallback)%n", criteria.getId());
                    continue;
                }
                if (isNone(verdict.evidence())) {
                    if (verdict.met()) System.out.printf("Criterion %d: met without evidence, not saved%n", criteria.getId());
                    continue;
                }
                analysisRepo.createCriteriaEvidence(analysis, criteria, verdict.met(), verdict.evidence());
            } catch (Exception e) {
                System.out.printf("Criterion %d failed: %s%n", criteria.getId(), e);
            }
        }
    }

    /** No evidence: empty, or "none" as the analyzers write it for a rejection. */
    static boolean isNone(String evidence) {
        return evidence == null || evidence.isBlank()
                || evidence.strip().replaceAll("[.\"']", "").equalsIgnoreCase("none");
    }
    private CompetenceAssessor assessor() {
        final Instance<CompetenceAssessor> selected = assessors.select(NamedLiteral.of(assessment));
        if (!selected.isResolvable())
            throw new IllegalStateException("Unknown artifact.assessment: " + assessment
                    + " (known: " + SingleCompetenceAssessor.NAME + ", " + BatchCompetenceAssessor.NAME + ")");
        return selected.get();
    }
}
