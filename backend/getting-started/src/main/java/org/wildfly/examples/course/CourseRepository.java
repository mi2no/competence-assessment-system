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

    /** Whether the user has the given role in the course. */
    public boolean hasRole(long courseId, int userId, CourseMember.Role role) {
        return !em.createQuery("""
                SELECT 1 FROM CourseMember m
                WHERE m.course.id = :courseId AND m.user.id = :userId AND m.role = :role
                """, Integer.class)
                .setParameter("courseId", courseId)
                .setParameter("userId", userId)
                .setParameter("role", role)
                .setMaxResults(1)
                .getResultList().isEmpty();
    }
}
