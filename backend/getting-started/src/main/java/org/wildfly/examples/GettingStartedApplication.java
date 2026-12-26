package org.wildfly.examples;

import jakarta.annotation.security.DeclareRoles;
import jakarta.ws.rs.ApplicationPath;
import jakarta.ws.rs.core.Application;
import org.eclipse.microprofile.auth.LoginConfig;
import org.wildfly.examples.auth.Roles;

@ApplicationPath("/hello")
@LoginConfig(authMethod = "MP-JWT", realmName = "competence-assessment-system")
@DeclareRoles({Roles.STUDENT, Roles.TEACHER})
public class GettingStartedApplication extends Application {

}
