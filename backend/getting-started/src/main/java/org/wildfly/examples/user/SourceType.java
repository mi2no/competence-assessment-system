package org.wildfly.examples.user;

import jakarta.persistence.*;

/**
 * Where a user (or course) comes from. Its {@code name} is the id of the
 * {@link org.wildfly.examples.auth.LoginMethod} that produces such users.
 */
@Entity
@Table(name = "source_type")
public class SourceType {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(nullable = false)
    private String name;

    public SourceType() {}

    public SourceType(String name) {
        this.name = name;
    }

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
