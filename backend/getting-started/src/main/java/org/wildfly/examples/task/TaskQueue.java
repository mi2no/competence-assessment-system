package org.wildfly.examples.task;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.wildfly.examples.artifact.Artifact;

@Entity
@Table(name = "task_queue")
public class TaskQueue {
    @Id
    @Column(name = "task_id")
    private long taskId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "task_id")
    @JsonIgnore
    private Task task;

    public enum State {
        WAITING, IN_PROGRESS, FAILED, DONE
    }

    @JdbcTypeCode(SqlTypes.ENUM)
    @Enumerated(EnumType.ORDINAL)
    private State state;

    public TaskQueue() {}

    public TaskQueue(Task task, State state) {
        //this.taskId = task.getId();
        this.task = task;
        this.state = state;
    }

    public long getTaskId() {
        return taskId;
    }

    public Task getTask() {
        return task;
    }

    public State getState() {
        return state;
    }

    public void setTask(Task task) {
        this.task = task;
    }

    public void setState(State state) {
        this.state = state;
    }
}