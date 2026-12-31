package org.wildfly.examples.auth;

/**
 * Thrown by a {@link LoginMethod} when the user cannot be logged in.
 * The message is sent to the client, so it must not reveal whether
 * the account exists (prefer "Invalid username or password").
 */
public class LoginFailedException extends Exception {

    public LoginFailedException(String message) {
        super(message);
    }

    public LoginFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}
