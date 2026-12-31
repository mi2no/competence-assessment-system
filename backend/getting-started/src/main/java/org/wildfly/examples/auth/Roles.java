package org.wildfly.examples.auth;

/**
 * Role names as they appear in the JWT "groups" claim.
 *
 * <p>There is only one: every logged-in user gets it, so {@code @RolesAllowed(Roles.USER)}
 * means "authenticated". Whether someone is a student or a teacher depends on the course
 * ({@link org.wildfly.examples.course.CourseMember}) and is checked against the database.</p>
 */
public final class Roles {
    public static final String USER = "user";

    private Roles() {}
}
