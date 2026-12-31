package org.wildfly.examples.course;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityGraph;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.wildfly.examples.auth.CurrentUser;
import org.wildfly.examples.auth.Roles;
import org.wildfly.examples.user.UserDirectories;
import org.wildfly.examples.user.UserInfo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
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

    @Inject
    UserDirectories directories;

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

    /* ---------------- course page ---------------- */

    /**
     * The current user's role in the course. Non-members get 404, the same as for a course that
     * does not exist, so the response does not reveal which course ids exist.
     */
    private CourseMember.Role requireMember(long courseId) {
        return repository.roleOf(courseId, currentUser.id()).orElseThrow(NotFoundException::new);
    }

    public record CourseDTO(
            long id,
            String sourceId,
            String source,
            CourseMember.Role myRole
    ) {}

    @GET
    @Path("/{id: \\d+}")
    @Produces(MediaType.APPLICATION_JSON)
    public CourseDTO getCourseInfo(@PathParam("id") long id) {
        final CourseMember.Role myRole = requireMember(id);

        final Course course = em.createQuery(
                        "SELECT c FROM Course c JOIN FETCH c.sourceType WHERE c.id = :id", Course.class)
                .setParameter("id", id)
                .getSingleResult();  // exists: the user is a member

        return new CourseDTO(course.getId(), course.getSourceId(), course.getSourceType().getName(), myRole);
    }

    public record MemberDTO(
            long userId,
            String nick,           // null if the user's source has no data for them
            CourseMember.Role role
    ) {}

    /** Members of the course: teachers first, then by nick. Nicks come from each user's source. */
    @GET
    @Path("/{id: \\d+}/members")
    @Produces(MediaType.APPLICATION_JSON)
    public List<MemberDTO> getMembers(@PathParam("id") long id) {
        requireMember(id);

        // What to load: member -> user -> sourceType (needed to pick the user's directory).
        // Kept out of the JPQL, so the query only filters and needs no fetch aliases.
        final EntityGraph<CourseMember> graph = em.createEntityGraph(CourseMember.class);
        graph.addSubgraph("user").addAttributeNodes("sourceType");

        final List<CourseMember> members = em.createQuery(
                        "SELECT m FROM CourseMember m WHERE m.course.id = :id", CourseMember.class)
                .setParameter("id", id)
                .setHint("jakarta.persistence.fetchgraph", graph)
                .getResultList();

        return members.stream()
                .map(m -> new MemberDTO(
                        m.getUser().getId(),
                        directories.find(m.getUser()).map(UserInfo::nick).orElse(null),
                        m.getRole()))
                .sorted(Comparator
                        .comparing((MemberDTO m) -> m.role() != CourseMember.Role.TEACHER)
                        .thenComparing(MemberDTO::nick, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
    }

    public record CriterionDTO(
            long id,
            String criterion,
            BigDecimal grade,
            boolean artifact
    ) {}

    @GET
    @Path("/{id: \\d+}/criteria")
    @Produces(MediaType.APPLICATION_JSON)
    public List<CriterionDTO> getCriteria(@PathParam("id") long id) {
        requireMember(id);

        return em.createQuery("""
                        SELECT new org.wildfly.examples.course.CourseEndpoint$CriterionDTO(
                            ac.id, ac.criterion, ac.grade, ac.artifact
                        )
                        FROM AssessmentCriteria ac
                        WHERE ac.course.id = :id
                        ORDER BY ac.grade, ac.id
                        """, CriterionDTO.class)
                .setParameter("id", id)
                .getResultList();
    }

    public record CourseTaskDTO(
            long id,
            String title,
            @JsonFormat(shape = JsonFormat.Shape.STRING)
            LocalDateTime creationDate,
            @JsonFormat(shape = JsonFormat.Shape.STRING)
            LocalDateTime dueDate
    ) {}

    @GET
    @Path("/{id: \\d+}/tasks")
    @Produces(MediaType.APPLICATION_JSON)
    public List<CourseTaskDTO> getTasks(@PathParam("id") long id) {
        requireMember(id);

        return em.createQuery("""
                        SELECT new org.wildfly.examples.course.CourseEndpoint$CourseTaskDTO(
                            t.id, t.title, t.creationDate, t.dueDate
                        )
                        FROM Task t
                        WHERE t.course.id = :id
                        ORDER BY t.dueDate, t.id
                        """, CourseTaskDTO.class)
                .setParameter("id", id)
                .getResultList();
    }
}
