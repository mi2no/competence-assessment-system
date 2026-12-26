package org.wildfly.examples.auth;

/** Role names as they appear in the JWT "groups" claim (lower-cased user.type). */
public final class Roles {
    public static final String STUDENT = "student";
    public static final String TEACHER = "teacher";

    private Roles() {}
}
