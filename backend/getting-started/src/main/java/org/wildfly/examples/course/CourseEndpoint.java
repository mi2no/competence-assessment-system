package org.wildfly.examples.course;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.wildfly.examples.auth.CurrentUser;
import org.wildfly.examples.auth.Roles;

import java.util.List;

@Path("/api/course")
@RolesAllowed(Roles.USER)
public class CourseEndpoint {

    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    @Inject
    CourseRepository repository;

    @Inject
    CurrentUser currentUser;

    @GET
    @Path("/get/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getCourse(@PathParam("id") long id) {
        final Course course = repository.getCourse(id);
        return course == null ? Response.status(Response.Status.NOT_FOUND).build() : Response.ok(course).build();
    }

    public record MyCourseDTO(
            long id,
            String sourceId,
            String source,
            CourseMember.Role role,
            long taskCount
    ) {}

    /** Courses the logged-in user belongs to, with the user's role in each. */
    @GET
    @Path("/mine")
    @Produces(MediaType.APPLICATION_JSON)
    public List<MyCourseDTO> getMyCourses() {
        return em.createQuery("""
                SELECT new org.wildfly.examples.course.CourseEndpoint$MyCourseDTO(
                    c.id, c.sourceId, st.name, m.role, COUNT(t)
                )
                FROM CourseMember m
                JOIN m.course c
                JOIN c.sourceType st
                LEFT JOIN Task t ON t.course = c
                WHERE m.user.id = :userId
                GROUP BY c.id, c.sourceId, st.name, m.role
                ORDER BY c.sourceId
                """, MyCourseDTO.class)
                .setParameter("userId", currentUser.id())
                .getResultList();
    }
}
