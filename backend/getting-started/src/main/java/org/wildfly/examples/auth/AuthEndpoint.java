package org.wildfly.examples.auth;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import org.wildfly.examples.user.User;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Path("/api/auth")
@PermitAll
public class AuthEndpoint {

    @Inject
    LoginMethods loginMethods;

    @Inject
    TokenService tokens;

    @Inject
    CurrentUser currentUser;

    public record LoginMethodDTO(String id, String displayName) {}

    /** The options the login screen offers. */
    @GET
    @Path("/methods")
    @Produces(MediaType.APPLICATION_JSON)
    public List<LoginMethodDTO> getLoginMethods() {
        return loginMethods.all().stream()
                .map(m -> new LoginMethodDTO(m.id(), m.displayName()))
                .toList();
    }

    public record TokenDTO(
            String token,
            int userId,
            String role,
            @JsonFormat(shape = JsonFormat.Shape.STRING)
            Instant expiresAt
    ) {}

    /**
     * Logs in with the chosen method and returns a JWT to send as
     * {@code Authorization: Bearer <token>}. The body is a flat JSON object whose
     * fields depend on the method, e.g. {"nick": "...", "password": "..."} for INTERNAL.
     */
    @POST
    @Path("/{methodId}/login")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public TokenDTO login(@PathParam("methodId") String methodId, Map<String, String> body)
            throws LoginFailedException {
        final LoginMethod method = loginMethods.get(methodId);
        final User user = method.login(new LoginRequest(body));
        final TokenService.IssuedToken issued = tokens.issue(user, method.id());

        return new TokenDTO(issued.token(), user.getId(), TokenService.roleOf(user), issued.expiresAt());
    }

    public record MeDTO(int userId, String source) {}

    /** Who the token belongs to; handy to check that a token works. */
    @GET
    @Path("/me")
    @RolesAllowed({Roles.STUDENT, Roles.TEACHER})
    @Produces(MediaType.APPLICATION_JSON)
    public MeDTO me() {
        return new MeDTO(currentUser.id(), currentUser.source());
    }
}
