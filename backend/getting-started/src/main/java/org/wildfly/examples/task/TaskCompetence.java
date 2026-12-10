package org.wildfly.examples.task;

import jakarta.persistence.*;
import org.wildfly.examples.competence.Competence;

import java.io.Serializable;
import java.util.Objects;

@Entity
@Table(name = "task_competence")
public class TaskCompetence {
    @Embeddable
    public static class TaskCompetenceId implements Serializable {

        @Column(name = "task_id")
        private Integer taskId;

        @Column(name = "competence_id")
        private Integer competenceId;

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof TaskCompetenceId that)) return false;
            return Objects.equals(taskId, that.taskId) && Objects.equals(competenceId, that.competenceId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(taskId, competenceId);
        }
    }

    @EmbeddedId
    private TaskCompetenceId id;

    @ManyToOne
    @MapsId("taskId")
    @JoinColumn(name = "task_id")
    private Task task;

    @ManyToOne
    @MapsId("competenceId")
    @JoinColumn(name = "competence_id")
    private Competence competence;

    private double score;

    public TaskCompetence() {}

    public TaskCompetence(Task task, Competence competence, double score) {
        this.id = new TaskCompetenceId();
        this.task = task;
        this.competence = competence;
        this.score = score;
    }

    public TaskCompetenceId getId() {
        return id;
    }

    public Task getTask() {
        return task;
    }

    public Competence getCompetence() {
        return competence;
    }

    public double getScore() {
        return score;
    }

    public void setTask(Task task) {
        this.task = task;
    }

    public void setCompetence(Competence competence) {
        this.competence = competence;
    }

    public void setScore(double score) {
        this.score = score;
    }
}
