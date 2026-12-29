package org.wildfly.examples.course;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/api/course")
public class CourseEndpoint {

    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    @Inject
    CourseRepository repository;

    @GET
    @Path("/get/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getCourse(@PathParam("id") long id) {
        final Course course = repository.getCourse(id);
        return course == null ? Response.status(Response.Status.NOT_FOUND).build() : Response.ok(course).build();
    }
}
