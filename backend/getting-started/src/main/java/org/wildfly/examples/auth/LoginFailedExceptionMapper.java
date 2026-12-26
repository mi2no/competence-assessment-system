package org.wildfly.examples.auth;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

import java.util.Map;

/** Turns a failed login into {@code 401 {"error": "..."}}. */
@Provider
public class LoginFailedExceptionMapper implements ExceptionMapper<LoginFailedException> {

    @Override
    public Response toResponse(LoginFailedException e) {
        return Response.status(Response.Status.UNAUTHORIZED)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("error", e.getMessage()))
                .build();
    }
}
