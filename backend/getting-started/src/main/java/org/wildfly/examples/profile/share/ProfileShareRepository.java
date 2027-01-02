package org.wildfly.examples.profile.share;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class ProfileShareRepository {

    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    /** The token is returned only here; later only its hash is known. */
    public record Created(String token, ProfileShare share) {}

    @Transactional
    public Created create(long userId, LocalDateTime expiresAt) {
        String token;
        String hash;
        do {
            token = ShareToken.generate();
            hash = ShareToken.hash(token);
        } while (em.find(ProfileShare.class, hash) != null);

        final ProfileShare share = new ProfileShare(hash, userId, expiresAt);
        em.persist(share);
        return new Created(token, share);
    }

    /** Empty for an unknown, an expired and a revoked token alike. */
    public Optional<ProfileShare> findActive(String token) {
        return em.createQuery("""
                SELECT s FROM ProfileShare s
                WHERE s.tokenHash = :hash AND s.revoked = false AND s.expiresAt > :now
                """, ProfileShare.class)
                .setParameter("hash", ShareToken.hash(token))
                .setParameter("now", LocalDateTime.now())
                .getResultStream()
                .findFirst();
    }

    public List<ProfileShare> activeOf(long userId) {
        return em.createQuery("""
                SELECT s FROM ProfileShare s
                WHERE s.userId = :userId AND s.revoked = false AND s.expiresAt > :now
                ORDER BY s.expiresAt DESC
                """, ProfileShare.class)
                .setParameter("userId", userId)
                .setParameter("now", LocalDateTime.now())
                .getResultList();
    }

    /** @return false if the user has no such link */
    @Transactional
    public boolean revoke(String tokenHash, long userId) {
        return em.createQuery("""
                UPDATE ProfileShare s SET s.revoked = true
                WHERE s.tokenHash = :hash AND s.userId = :userId
                """)
                .setParameter("hash", tokenHash)
                .setParameter("userId", userId)
                .executeUpdate() > 0;
    }
}
