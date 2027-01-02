package org.wildfly.examples.profile.share;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.wildfly.examples.auth.CurrentUser;
import org.wildfly.examples.auth.Roles;

import java.time.LocalDateTime;
import java.util.List;

/** The logged-in user's links to their own profile. */
@Path("/api/share")
@RolesAllowed(Roles.USER)
public class ProfileShareEndpoint {

    @Inject
    ProfileShareRepository shares;

    @Inject
    CurrentUser currentUser;

    @Inject
    @ConfigProperty(name = "profile.share.days", defaultValue = "14")
    int lifetimeDays;

    /** @param id hash of the token: identifies the link, but does not open it */
    public record ShareDTO(
            String id,
            @JsonFormat(shape = JsonFormat.Shape.STRING)
            LocalDateTime expiresAt
    ) {
        static ShareDTO of(ProfileShare share) {
            return new ShareDTO(share.getTokenHash(), share.getExpiresAt());
        }
    }

    public record CreatedShareDTO(String token, ShareDTO share) {}

    @POST
    @Produces(MediaType.APPLICATION_JSON)
    public CreatedShareDTO create() {
        final var created = shares.create(currentUser.id(), LocalDateTime.now().plusDays(lifetimeDays));
        return new CreatedShareDTO(created.token(), ShareDTO.of(created.share()));
    }

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public List<ShareDTO> active() {
        return shares.activeOf(currentUser.id()).stream().map(ShareDTO::of).toList();
    }

    @DELETE
    @Path("/{id}")
    public void revoke(@PathParam("id") String id) {
        if (!shares.revoke(id, currentUser.id())) throw new NotFoundException();
    }
}
