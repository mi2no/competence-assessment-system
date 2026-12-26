package org.wildfly.examples.user;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

/**
 * A user of this system. Personal data (name, e-mail, ...) is not stored here:
 * it lives in the user's source, identified by {@link #sourceType} and {@link #sourceId}.
 * The rest of the application refers to users only by {@link #id}.
 */
@Entity
@Table(name = "`user`")  // quoted: "user" is a reserved word in many databases
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_type_id")
    private SourceType sourceType;

    /** Identifier of the user inside its source. */
    @Column(name = "source_id", nullable = false)
    private int sourceId;

    /** Role in the system, e.g. "student" or "teacher". */
    @Column(nullable = false)
    private String type;

    public User() {}

    public User(SourceType sourceType, int sourceId, String type) {
        this.sourceType = sourceType;
        this.sourceId = sourceId;
        this.type = type;
    }

    public int getId() {
        return id;
    }

    public SourceType getSourceType() {
        return sourceType;
    }

    public int getSourceId() {
        return sourceId;
    }

    public String getType() {
        return type;
    }
}
