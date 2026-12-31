package org.wildfly.examples.user;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.wildfly.examples.course.Course;
import org.wildfly.examples.course.CourseMember;
import org.wildfly.examples.task.Task;

import java.util.Set;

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
    private long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_type_id")
    private SourceType sourceType;

    /** Identifier of the user inside its source. */
    @Column(name = "source_id", nullable = false)
    private long sourceId;

    @JsonIgnore
    @OneToMany(mappedBy = "user")
    private Set<CourseMember> memberships;

    @JsonIgnore
    @ManyToMany
    @JoinTable(
            name = "user_task",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "task_id")
    )
    private Set<Task> tasks;

    public User() {}

    public User(SourceType sourceType, long sourceId) {
        this.sourceType = sourceType;
        this.sourceId = sourceId;
    }

    public long getId() {
        return id;
    }

    public SourceType getSourceType() {
        return sourceType;
    }

    public long getSourceId() {
        return sourceId;
    }

    public Set<CourseMember> getMemberships() {
        return memberships;
    }

    public Set<Task> getTasks() {
        return tasks;
    }
}
