package org.wildfly.examples.auth;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.jwt.JsonWebToken;

/**
 * The user who sent the current request, read from the verified JWT.
 * Use it instead of trusting a user id sent in the URL or the body.
 */
@RequestScoped
public class CurrentUser {

    @Inject
    JsonWebToken jwt;

    /** Internal id ({@code user.id}). */
    public int id() {
        return Integer.parseInt(jwt.getSubject());
    }

    public boolean hasRole(String role) {
        return jwt.getGroups().contains(role);
    }

    /** Login method the user came from (= source_type.name). */
    public String source() {
        return jwt.getClaim(TokenService.SOURCE_CLAIM);
    }
}
