package org.wildfly.examples.user;

import java.util.Optional;

/**
 * Provides data about users of one source. How it gets the data (own table,
 * external API, ...) is up to the implementation.
 *
 * <p>Separate from {@link org.wildfly.examples.auth.LoginMethod}: a source may
 * provide data without offering a login, or the other way round. Implementations
 * are stateless CDI beans, like login methods.</p>
 */
public interface UserDirectory {

    /** The source this directory serves; equals {@code source_type.name}. */
    String sourceId();

    /**
     * Data of the given user, whose {@link User#getSourceType()} is this source.
     *
     * @return empty if the source has no record for {@link User#getSourceId()}
     */
    Optional<UserInfo> find(User user);
}
