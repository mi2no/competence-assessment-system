package org.wildfly.examples.profile.share;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.CacheControl;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.wildfly.examples.profile.ProfileRepository;
import org.wildfly.examples.user.UserDirectories;
import org.wildfly.examples.user.UserInfo;
import org.wildfly.examples.user.UserRepository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Read-only profile for a visitor with a link, e.g. an employer. Needs no login: the token
 * gives access, and the student is always taken from it, never from the request.
 * Source code, file names and results of the course criteria are not available here.
 *
 * <p>The token is sent in a header, because servers and proxies usually log URLs.</p>
 */
@Path("/api/shared")
@PermitAll
@Produces(MediaType.APPLICATION_JSON)
public class SharedProfileEndpoint {
    /**
     * Not {@code Authorization: Bearer}: that header carries the JWT of a logged-in user, and WildFly
     * would try to verify this token as a JWT and answer 401 before the request gets here.
     */
    public static final String TOKEN_HEADER = "X-Share-Token";

    @HeaderParam(TOKEN_HEADER)
    String token;

    @Inject
    ProfileShareRepository shares;

    @Inject
    ProfileRepository profiles;

    @Inject
    UserRepository users;

    @Inject
    UserDirectories directories;

    public record SharedProfileDTO(
            String nick,
            @JsonFormat(shape = JsonFormat.Shape.STRING)
            LocalDateTime expiresAt,
            List<ProfileRepository.CompetenceProgress> competencies
    ) {}

    @GET
    @Path("/profile")
    public Response profile() {
        final ProfileShare share = requireShare();
        final String nick = users.find(share.getUserId())
                .flatMap(directories::find)
                .map(UserInfo::nick)
                .orElse(null);

        return noStore(new SharedProfileDTO(nick, share.getExpiresAt(),
                profiles.competenceProgress(share.getUserId())));
    }

    @GET
    @Path("/competencies/{competenceId}/evidence")
    public Response evidence(@PathParam("competenceId") int competenceId) {
        return noStore(profiles.evidence(requireShare().getUserId(), competenceId));
    }

    /** The same 404 for every unusable token, so a visitor cannot tell if it ever existed. */
    private ProfileShare requireShare() {
        if (token == null) throw new NotFoundException();
        return shares.findActive(token).orElseThrow(NotFoundException::new);
    }

    /** Not cached, so a revoked link stops working at once. */
    private static Response noStore(Object entity) {
        final CacheControl cache = new CacheControl();
        cache.setNoStore(true);
        return Response.ok(entity).cacheControl(cache).build();
    }
}
