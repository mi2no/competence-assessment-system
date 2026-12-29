package org.wildfly.examples.course;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class CourseRepository {

    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    @Transactional
    public Course getCourse(long id) {
        return em.createQuery("SELECT c FROM Course c JOIN FETCH c.assessmentCriteria WHERE c.id = :id", Course.class)
                .setParameter("id", id).getSingleResultOrNull();
    }
}
