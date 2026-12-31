package org.wildfly.examples.task;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import org.wildfly.examples.competence.Competence;

@ApplicationScoped
public class TaskCompetenceRepository {
    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    /**
     * Persists a task-competence link. Works on ids, so it is safe to call with detached
     * entities from outside a transaction (e.g. from the background worker).
     * The inverse collection {@link Task#getCompetences()} is not touched: it is the
     * non-owning side and will be loaded fresh from the database when needed.
     */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public TaskCompetence create(long taskId, int competenceId, double score) {
        final Task task = em.getReference(Task.class, taskId);
        final Competence competence = em.getReference(Competence.class, competenceId);
        final TaskCompetence tc = new TaskCompetence(task, competence, score);

        em.persist(tc);
        return tc;
    }
}
