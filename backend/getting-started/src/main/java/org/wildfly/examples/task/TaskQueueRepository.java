package org.wildfly.examples.task;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.NotFoundException;
import org.hibernate.Hibernate;
import org.wildfly.examples.artifact.Artifact;
import org.wildfly.examples.artifact.ArtifactQueue;

import java.util.List;

@ApplicationScoped
public class TaskQueueRepository {

    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void resetInProgress() {          // sprzątanie po awarii/restarcie
        em.createQuery("UPDATE TaskQueue q SET q.state = :w WHERE q.state = :p OR q.state = :f")
                .setParameter("w", TaskQueue.State.WAITING)
                .setParameter("p", TaskQueue.State.IN_PROGRESS)
                .setParameter("f", TaskQueue.State.FAILED)
                .executeUpdate();
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public Task claimNext() {
        final List<TaskQueue> list = em.createQuery(
                        "SELECT q FROM TaskQueue q JOIN FETCH q.task WHERE q.state = :w ORDER BY q.id", TaskQueue.class)
                .setParameter("w", TaskQueue.State.WAITING)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .setMaxResults(1)
                .getResultList();

        if (list.isEmpty()) return null;

        final TaskQueue item = list.get(0);
        item.setState(TaskQueue.State.IN_PROGRESS);

        //Hibernate.initialize(item.artifact.getTask()); // Initialize task proxy

        return item.getTask();
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void finish(long id) {
        final TaskQueue queued = em.createQuery(
                "SELECT q FROM TaskQueue q WHERE q.taskId = :id", TaskQueue.class
        ).setParameter("id", id).getSingleResultOrNull();

        if (queued == null) throw new NotFoundException();

        queued.setState(TaskQueue.State.DONE);
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void fail(long id) {
        final TaskQueue queued = em.createQuery(
                "SELECT q FROM TaskQueue q WHERE q.taskId = :id", TaskQueue.class
        ).setParameter("id", id).getSingleResultOrNull();

        if (queued == null) throw new NotFoundException();

        queued.setState(TaskQueue.State.FAILED);
    }
}
