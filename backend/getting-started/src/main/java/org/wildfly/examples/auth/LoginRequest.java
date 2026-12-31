package org.wildfly.examples.auth;

import java.util.Map;
import java.util.Optional;

/**
 * Whatever the client sent to log in, as key–value pairs. Which keys matter
 * (username/password, a code from a redirect, ...) is decided by each {@link LoginMethod}.
 */
public record LoginRequest(Map<String, String> parameters) {

    public LoginRequest {
        parameters = parameters == null ? Map.of() : Map.copyOf(parameters);
    }

    public Optional<String> get(String key) {
        return Optional.ofNullable(parameters.get(key)).filter(v -> !v.isBlank());
    }

    /** Returns the value or fails the login if it is missing. */
    public String require(String key) throws LoginFailedException {
        return get(key).orElseThrow(() -> new LoginFailedException("Missing field: " + key));
    }
}
