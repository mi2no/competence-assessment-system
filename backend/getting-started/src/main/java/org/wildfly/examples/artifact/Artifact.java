package org.wildfly.examples.artifact;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.wildfly.examples.task.Task;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "artifact")
public class Artifact {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public long id;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    public LocalDateTime date;

    @JsonFormat(shape = JsonFormat.Shape.STRING)
    public String description;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(nullable = false, unique = true, length = 16)
    public UUID uuid;

    @Column(name = "user_id")
    public long userId;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "task_id")
    public Task task;

    public Artifact() {}

    public Artifact(long id, LocalDateTime date, String description, UUID uuid, long userId, Task task) {
        this.id = id;
        this.date = date;
        this.description = description;
        this.uuid = uuid;
        this.userId = userId;
        this.task = task;
    }

    public long getId() {
        return id;
    }

    public LocalDateTime getDate() {
        return date;
    }

    public String getDescription() {
        return description;
    }

    public UUID getUuid() {
        return uuid;
    }

    public long getUserId() {
        return userId;
    }

    public Task getTask() {
        return task;
    }
}
