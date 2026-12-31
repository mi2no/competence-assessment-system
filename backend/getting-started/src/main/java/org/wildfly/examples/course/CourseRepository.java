package org.wildfly.examples.course;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import org.wildfly.examples.user.User;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class CourseRepository {

    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    @Transactional
    public Course getCourse(long id) {
        return em.createQuery("SELECT c FROM Course c JOIN FETCH c.assessmentCriteria WHERE c.id = :id", Course.class)
                .setParameter("id", id).getSingleResultOrNull();
    }

    /** The user's role in the course, or empty if the user is not a member (or the course does not exist). */
    public Optional<CourseMember.Role> roleOf(long courseId, long userId) {
        return em.createQuery("""
                SELECT m.role FROM CourseMember m
                WHERE m.course.id = :courseId AND m.user.id = :userId
                """, CourseMember.Role.class)
                .setParameter("courseId", courseId)
                .setParameter("userId", userId)
                .getResultStream().findFirst();
    }

    /**
     * The users among {@code userIds} who are students of the course. Ids of non-members, of
     * teachers and of unknown users are left out, so compare the sizes to detect them.
     */
    public List<User> studentsAmong(long courseId, Collection<Long> userIds) {
        if (userIds.isEmpty()) return List.of();  // "IN ()" is not valid SQL

        return em.createQuery("""
                SELECT m.user FROM CourseMember m
                WHERE m.course.id = :courseId AND m.role = :role AND m.user.id IN :ids
                """, User.class)
                .setParameter("courseId", courseId)
                .setParameter("role", CourseMember.Role.STUDENT)
                .setParameter("ids", userIds)
                .getResultList();
    }

    /** Whether the user has the given role in the course. */
    public boolean hasRole(long courseId, long userId, CourseMember.Role role) {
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
