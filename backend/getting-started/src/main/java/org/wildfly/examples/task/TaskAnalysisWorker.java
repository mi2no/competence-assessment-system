package org.wildfly.examples.task;

import jakarta.annotation.Resource;
import jakarta.enterprise.concurrent.ManagedExecutorService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.Initialized;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.wildfly.examples.artifact.ArtifactStorage;
import org.wildfly.examples.competence.retrieval.CandidateRetrieval;
import org.wildfly.examples.competence.retrieval.Candidates;
import org.wildfly.examples.competence.retrieval.RetrievalInput;
import org.wildfly.examples.competence.CompetenceRepository;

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
    CandidateRetrieval retrieval;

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

    /**
     * Candidates the assignment calls for: the assignment group of the retriever, from the assignment
     * and the texts generated from it. Stored with the task; the artifact worker adds them to the
     * candidates it finds in each solution.
     */
    private void analyze(Task item) {
        final String assignment = item.getDescription();
        final RetrievalInput input = new RetrievalInput(assignment,
                describer.describe(assignment), describer.listSkills(assignment), null);

        for (Candidates.Candidate c : retrieval.retriever().retrieve(input).candidates())
            taskCompetenceRepo.create(item.getId(), c.competenceId(), c.score());
    }
}
