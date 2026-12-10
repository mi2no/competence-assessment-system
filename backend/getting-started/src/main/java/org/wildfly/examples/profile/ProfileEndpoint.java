package org.wildfly.examples.profile;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;

@Path("/api/profile")
public class ProfileEndpoint {

    @Inject
    ProfileRepository repo;

    @GET
    @Path("/{userId}/competencies")
    @Produces(MediaType.APPLICATION_JSON)
    public List<ProfileRepository.CompetenceProgress> getUserCompetencies(@PathParam("userId") int userId) {
        return repo.competenceProgress(userId);
    }
}
