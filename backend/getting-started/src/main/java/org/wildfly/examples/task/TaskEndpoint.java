package org.wildfly.examples.task;

import jakarta.annotation.security.RolesAllowed;
import org.wildfly.examples.auth.CurrentUser;
import org.wildfly.examples.auth.Roles;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.jboss.resteasy.plugins.providers.multipart.InputPart;
import org.jboss.resteasy.plugins.providers.multipart.MultipartFormDataInput;
import org.wildfly.examples.artifact.Artifact;
import org.wildfly.examples.artifact.ArtifactQueue;
import org.wildfly.examples.artifact.ArtifactStorage;
import org.wildfly.examples.competence.Competence;
import org.wildfly.examples.course.Course;
import org.wildfly.examples.course.CourseMember;
import org.wildfly.examples.course.CourseRepository;
import org.wildfly.examples.user.User;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Path("/api/task")
@RolesAllowed(Roles.USER)
public class TaskEndpoint {

    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    @Inject
    ArtifactStorage storage;

    @Inject
    CurrentUser currentUser;

    @Inject
    CourseRepository courses;
    @Inject
    private TaskRepository taskRepository;

    public record QueuedArtifact(
            UUID uuid
    ) {}

    @Inject
    Event<QueuedArtifact> queued;

    @Inject
    Event<Task> taskQueued;

    @GET
    @RolesAllowed(Roles.USER)
    @Path("/get")
    @Produces(MediaType.APPLICATION_JSON)
    public List<Task> getTasks() {
        return taskRepository.getUserTasks(currentUser.id());
    }

    @GET
    @Path("/get/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getTaskById(@PathParam("id") long id) {
        final Task task =
                em.createQuery("SELECT t FROM Task t WHERE t.id = :id", Task.class)
                        .setParameter("id", id).getSingleResultOrNull();

        return task == null ?
                Response.status(Response.Status.NOT_FOUND).build() : Response.ok().entity(task).build();
    }

    public record CreateTaskDTO (
            String title,
            String description,
            @JsonFormat(shape = JsonFormat.Shape.STRING)
            LocalDateTime active,
            @JsonFormat(shape = JsonFormat.Shape.STRING)
            LocalDateTime due,
            long courseId,     // the teacher is the logged-in user, not a field of the request
            List<Long> studentIds  // assigned students (user_task); each must be a STUDENT of the course
    ) {}

    @POST
    @Transactional
    @Path("/create")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response createTask(CreateTaskDTO createTask) {
        if (!courses.hasRole(createTask.courseId, currentUser.id(), CourseMember.Role.TEACHER))
            throw new ForbiddenException();
        if (createTask.active.isBefore(LocalDateTime.now())) return Response.status(Response.Status.BAD_REQUEST).build();

        final Set<Long> studentIds = createTask.studentIds == null ? Set.of() : new HashSet<>(createTask.studentIds);
        final List<User> students = courses.studentsAmong(createTask.courseId, studentIds);
        if (students.size() != studentIds.size())
            throw new BadRequestException("Every assigned user must be a student of this course");

        final Task task = new Task(
                createTask.title, createTask.description, createTask.active,
                createTask.due, currentUser.id(), em.find(Course.class, createTask.courseId)
        );

        em.persist(task);
        // User owns the user_task mapping, so the rows are written from its side
        for (User student : students) student.getTasks().add(task);
        em.persist(new TaskQueue(task, TaskQueue.State.WAITING));
        taskQueued.fire(task);

        return Response.ok().build();
    }

    public record CompetenceDTO (
            Competence competence,
            double score
    ) {}

    @GET
    @Path("/competencies/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getTaskCompetencies(@PathParam("id") long id) {
        final List<TaskCompetence> taskCompetence =
            em.createQuery("SELECT tc FROM TaskCompetence tc JOIN FETCH tc.competence WHERE tc.task.id = :id", TaskCompetence.class)
                    .setParameter("id", id).getResultList();

        final List<CompetenceDTO> competencies = taskCompetence.stream()
                .map(e -> new CompetenceDTO(e.getCompetence(), e.getScore()))
                .sorted(Comparator.comparingDouble(CompetenceDTO::score).reversed())
                .toList();

        return Response.ok().entity(competencies).build();
    }

    @GET
    @Path("/solution/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getTaskSolution(@PathParam("id") long id) {
        final Artifact solution =
                em.createQuery("SELECT a FROM Artifact a WHERE a.task.id = :id AND a.userId = :userId", Artifact.class)
                        .setParameter("id", id)
                        .setParameter("userId", currentUser.id())
                        .getSingleResultOrNull();

        return solution == null ?
                Response.status(Response.Status.NOT_FOUND).build() : Response.ok().entity(solution).build();
    }

    @POST
    @Transactional
    @Path("{id}/solution/upload")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    public Response uploadSolution(@PathParam("id") long taskId, MultipartFormDataInput input) {
        { // Check if task of given id exists
            final Long id = em.createQuery("SELECT t.id FROM Task t WHERE t.id = :id", Long.class)
                    .setParameter("id", taskId).getSingleResultOrNull();

            if (id == null) return Response.status(Response.Status.NOT_FOUND).build();
        }
        // TODO check if user can access this task

        final List<InputPart> files = input.getFormDataMap().get("files");

        if (files == null || files.isEmpty()) return Response.status(Response.Status.BAD_REQUEST).build();

        for (InputPart file : files)
            System.out.println(file.getFileName());

        try {
            final List<ArtifactStorage.FileData> filesData = new ArrayList<>(files.size());

            for (var file : files) filesData.add(new ArtifactStorage.FileData(file.getFileName(), file.getBody()));

            final UUID storedId = storage.store(filesData);

            final Artifact artifact = new Artifact(
                    0, LocalDateTime.now(), "", storedId, currentUser.id(), em.getReference(Task.class, taskId)
            );

            em.persist(artifact);

            em.persist(new ArtifactQueue(artifact, ArtifactQueue.State.WAITING));
            queued.fire(new QueuedArtifact(storedId));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        return Response.ok().build();
    }
}
