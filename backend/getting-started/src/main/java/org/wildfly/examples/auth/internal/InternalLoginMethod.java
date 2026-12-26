package org.wildfly.examples.auth.internal;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.wildfly.examples.auth.LoginFailedException;
import org.wildfly.examples.auth.LoginMethod;
import org.wildfly.examples.auth.LoginRequest;
import org.wildfly.examples.user.User;

/**
 * Logs in with a nick and a plain-text password from the internal_user table.
 * For debugging the prototype only — never enable it in a real deployment.
 *
 * <p>Expected request fields: {@code nick}, {@code password}.</p>
 */
@ApplicationScoped
public class InternalLoginMethod implements LoginMethod {

    /** Must match source_type.name of internal users. */
    public static final String ID = "INTERNAL";

    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "Internal account (debug)";
    }

    @Override
    public User login(LoginRequest request) throws LoginFailedException {
        final String nick = request.require("nick");
        final String password = request.require("password");

        // One query, one generic error: the response doesn't reveal whether the nick exists
        return em.createQuery("""
                SELECT u FROM User u
                JOIN u.sourceType st
                JOIN InternalAccount acc ON acc.id = u.sourceId
                WHERE st.name = :source
                  AND acc.nick = :nick
                  AND acc.password = :password
                """, User.class)
                .setParameter("source", ID)
                .setParameter("nick", nick)
                .setParameter("password", password)
                .getResultStream()
                .findFirst()
                .orElseThrow(() -> new LoginFailedException("Invalid nick or password"));
    }
}
