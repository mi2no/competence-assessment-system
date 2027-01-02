package org.wildfly.examples.profile.share;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * A link that shows a student's profile to someone without an account.
 *
 * <p>Only the hash of the token is stored, so the table alone does not give access to any
 * profile. Rows are never deleted, also after they expire or are revoked: the primary key
 * then guarantees that a token is never issued twice, for the same or another student.</p>
 */
@Entity
@Table(name = "profile_share")
public class ProfileShare {
    @Id
    @Column(name = "token_hash", length = 64)
    private String tokenHash;

    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(nullable = false)
    private boolean revoked;

    public ProfileShare() {}

    public ProfileShare(String tokenHash, long userId, LocalDateTime expiresAt) {
        this.tokenHash = tokenHash;
        this.userId = userId;
        this.expiresAt = expiresAt;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public long getUserId() {
        return userId;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public boolean isRevoked() {
        return revoked;
    }
}
