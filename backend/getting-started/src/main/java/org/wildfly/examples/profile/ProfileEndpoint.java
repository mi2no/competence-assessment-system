package org.wildfly.examples.profile;

import jakarta.annotation.security.RolesAllowed;
import org.wildfly.examples.auth.CurrentUser;
import org.wildfly.examples.auth.Roles;

import jakarta.inject.Inject;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;

@Path("/api/profile")
@RolesAllowed(Roles.USER)
public class ProfileEndpoint {

    @Inject
    ProfileRepository repo;

    @Inject
    CurrentUser currentUser;

    @GET
    @Path("/{userId}/competencies")
    @Produces(MediaType.APPLICATION_JSON)
    public List<ProfileRepository.CompetenceProgress> getUserCompetencies(@PathParam("userId") long userId) {
        return repo.competenceProgress(userId);
    }

    /** Only for the profile's owner: the evidence describes the contents of the solutions. */
    @GET
    @Path("/{userId}/competencies/{competenceId}/evidence")
    @Produces(MediaType.APPLICATION_JSON)
    public List<ProfileRepository.CompetenceEvidence> getEvidence(@PathParam("userId") long userId,
                                                                  @PathParam("competenceId") int competenceId) {
        if (userId != currentUser.id()) throw new ForbiddenException();
        return repo.evidence(userId, competenceId);
    }
}
