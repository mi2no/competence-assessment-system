package org.wildfly.examples.task;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import org.hibernate.Hibernate;

import java.util.List;

@ApplicationScoped
public class TaskRepository {

    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public List<TaskCompetence> initializeCompetencies(long taskId) {
        final Task task = em.find(Task.class, taskId);

        Hibernate.initialize(task.getCompetences());

        return task.getCompetences();
    }

    public List<Task> getUserTasks(long userId) {
        return em.createQuery("SELECT t FROM User u JOIN u.tasks t WHERE u.id = :userId", Task.class)
                .setParameter("userId", userId).getResultList();
    }
}
