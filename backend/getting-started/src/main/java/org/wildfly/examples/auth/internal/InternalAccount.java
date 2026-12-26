package org.wildfly.examples.auth.internal;

import jakarta.persistence.*;

/**
 * Debug-only account of the INTERNAL source. The password is stored in plain text
 * on purpose: this source exists only to run the prototype without an external system.
 * A {@link org.wildfly.examples.user.User} points to it with source_id = id.
 */
@Entity
@Table(name = "internal_user")
public class InternalAccount {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @Column(nullable = false, unique = true)
    private String nick;

    @Column(nullable = false)
    private String password;

    public InternalAccount() {}

    public int getId() {
        return id;
    }

    public String getNick() {
        return nick;
    }
}
