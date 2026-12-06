package org.wildfly.examples.task;

import dev.langchain4j.invocation.InvocationParameters;
import jakarta.annotation.Resource;
import jakarta.enterprise.concurrent.ManagedExecutorService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.Initialized;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.wildfly.examples.analysis.AnalysisRepository;
import org.wildfly.examples.artifact.*;
import org.wildfly.examples.competence.CompetenceIndexer;
import org.wildfly.examples.competence.CompetenceRepository;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

@ApplicationScoped
public class TaskAnalysisWorker {
    @Inject
    TaskQueueRepository repo;

    @Inject
    CompetenceRepository competenceRepo;

    @Inject
    TaskCompetenceRepository taskCompetenceRepo;

    @Inject
    AssignmentDescriber describer;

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

    void onQueued(@Observes(during = TransactionPhase.AFTER_SUCCESS) Task task) {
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
                Task item;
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

    record Match(
            int competenceId,
            double score
    ) {}

    static void RRF(List<Match> matches, Map<Integer, Double> map, double weight) {
        for (int i = 0; i < matches.size(); ++i) {
            double score = map.getOrDefault(matches.get(i).competenceId(), 0.);
            score += weight / (60 + i + 1);
            map.put(matches.get(i).competenceId(), score);
        }
    }

    private void analyze(Task item) throws Exception {
        final int topK = 20;

        String[] description; // The generated description in English divided by sentences
        String[] competencies; // A list of *possibly* required competencies to solve the task
        // TODO maybe competencies should also be split????

        try {
            description = describer.describe(item.getDescription()).split("\\.");
        } catch (Exception e) {
            throw new Exception(); //TODO replace with a dedicated Describer Exception
        }

        try {
            competencies = describer.listSkills(item.getDescription()).split("\n");
        } catch (Exception e) {
            throw new Exception(); //TODO replace with a dedicated Describer Exception
        }

        // Matching existing ESCO competencies to the generated list
        final Map<Integer, Double> competenceMap = new HashMap<>();

        final List<Match> fromDescription;
        {
            for (String s : description) {
                if (s.isBlank()) continue;

                final List<Match> matches = indexer.search(
                        String.format("""
Instruct:Given an observation about an assignment, retrieve entries matching the description
Query:%s""",
                                s), topK)
                        .stream().map(e -> new Match(e.competenceId(), e.score()))
                        .sorted(Comparator.comparingDouble(Match::score).reversed()).toList();

                RRF(matches, competenceMap, 1);
            }

            fromDescription = competenceMap.entrySet().stream()
                    .map(e -> new Match(e.getKey(), e.getValue()))
                    .sorted(Comparator.comparingDouble(Match::score).reversed()).toList();
        }
        competenceMap.clear();

        final List<Match> fromCompetencies;
        {
            for (String s : competencies) {
                if (s.isBlank()) continue;

                final List<Match> matches = indexer.search(
                                String.format("""
Instruct:Given a competence, retrieve competencies that are similar, or are a part of it
Query:%s""",
                                        s), topK)
                        .stream().map(e -> new Match(e.competenceId(), e.score()))
                        .sorted(Comparator.comparingDouble(Match::score).reversed()).toList();

                RRF(matches, competenceMap, 1);
            }

            fromCompetencies = competenceMap.entrySet().stream()
                    .map(e -> new Match(e.getKey(), e.getValue()))
                    .sorted(Comparator.comparingDouble(Match::score).reversed()).toList();
        }
        competenceMap.clear();

        RRF(fromDescription, competenceMap, .4);
        RRF(fromCompetencies, competenceMap, .6);

        final List<Match> merged = competenceMap.entrySet().stream()
                .map(e -> new Match(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingDouble(Match::score).reversed())
                .limit(topK).toList();

        // Add entries to database
        for (Match m : merged) {
            taskCompetenceRepo.create(item.getId(), m.competenceId(), m.score());
        }
    }
}
