package org.wildfly.examples.auth.internal;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.wildfly.examples.user.User;
import org.wildfly.examples.user.UserDirectory;
import org.wildfly.examples.user.UserInfo;

import java.util.Optional;

/** User data of the INTERNAL source: read from the internal_user table. */
@ApplicationScoped
public class InternalUserDirectory implements UserDirectory {

    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    @Override
    public String sourceId() {
        return InternalLoginMethod.ID;
    }

    @Override
    public Optional<UserInfo> find(User user) {
        return Optional.ofNullable(em.find(InternalAccount.class, user.getSourceId()))
                .map(account -> new UserInfo(account.getNick()));
    }
}
