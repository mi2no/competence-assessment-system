package org.wildfly.examples.auth;

import org.wildfly.examples.user.User;

/**
 * One way of logging in. How it verifies the user (password, external service,
 * test shortcut, ...) is entirely up to the implementation; the only contract is:
 * given the data the client sent, return a user of this system or fail.
 *
 * <p>Implementations are CDI beans (e.g. {@code @ApplicationScoped}) and must be
 * stateless: one instance serves every request. Per-user state belongs in the
 * token issued after login, never in the bean.</p>
 */
public interface LoginMethod {

    /**
     * Stable identifier used in URLs and tokens. It equals {@code source_type.name}
     * of the users this method returns.
     */
    String id();

    /** Human-readable name shown on the login screen. */
    String displayName();

    /**
     * Verifies the request and returns the matching user of this system.
     *
     * @throws LoginFailedException if the data is missing, invalid or the user is not allowed in
     */
    User login(LoginRequest request) throws LoginFailedException;
}
