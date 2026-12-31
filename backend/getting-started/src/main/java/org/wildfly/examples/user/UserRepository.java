package org.wildfly.examples.user;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import java.util.Optional;

@ApplicationScoped
public class UserRepository {

    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    /** The user with its source already loaded, so it can be used outside a transaction. */
    public Optional<User> find(long id) {
        return em.createQuery("""
                SELECT u FROM User u
                JOIN FETCH u.sourceType
                WHERE u.id = :id
                """, User.class)
                .setParameter("id", id)
                .getResultStream()
                .findFirst();
    }
}
