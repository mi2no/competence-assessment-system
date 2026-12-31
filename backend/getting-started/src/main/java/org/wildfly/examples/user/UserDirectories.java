package org.wildfly.examples.user;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.ws.rs.NotFoundException;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Registry of all {@link UserDirectory} beans, and the single entry point for
 * reading user data: it picks the directory by the user's source.
 */
@ApplicationScoped
public class UserDirectories {

    private final Map<String, UserDirectory> bySource = new HashMap<>();

    public UserDirectories() {}  // required by CDI for the client proxy

    @Inject
    public UserDirectories(@Any Instance<UserDirectory> all) {
        for (UserDirectory directory : all) {
            final UserDirectory previous = bySource.putIfAbsent(directory.sourceId(), directory);
            if (previous != null) {
                throw new IllegalStateException("Duplicate user directory for source '" + directory.sourceId() + "': "
                        + previous.getClass().getName() + " and " + directory.getClass().getName());
            }
        }
    }

    /**
     * @throws IllegalStateException if no directory serves the user's source (a deployment error)
     * @throws NotFoundException (404) if the source has no data for this user
     */
    public UserInfo infoOf(User user) {
        return find(user).orElseThrow(() -> new NotFoundException(
                "Source '" + user.getSourceType().getName() + "' has no data for user " + user.getId()));
    }

    /**
     * Like {@link #infoOf}, but empty when the source has no data for the user, e.g. in lists
     * where one missing account should not fail the whole response.
     *
     * @throws IllegalStateException if no directory serves the user's source (a deployment error)
     */
    public Optional<UserInfo> find(User user) {
        final String source = user.getSourceType().getName();
        final UserDirectory directory = bySource.get(source);

        if (directory == null) {
            throw new IllegalStateException("No user directory for source '" + source + "'");
        }

        return directory.find(user);
    }
}
