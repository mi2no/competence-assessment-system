package org.wildfly.examples.task;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.wildfly.examples.course.Course;

import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "task")
public class Task {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Integer id;

    @NotBlank
    public String title;

    @NotBlank
    public String description;

    @NotNull
    @Column(name = "creation_date")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    public LocalDateTime creationDate;

    @NotNull
    @Column(name = "due_date")
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    public LocalDateTime dueDate;

    @NotNull
    @Column(name = "teacher_id")
    public Integer teacherId;

    @JsonIgnore
    @ManyToOne
    @JoinColumn(name = "course_id")
    public Course course;

    @JsonIgnore
    @OneToMany(mappedBy = "task")
    private List<TaskCompetence> competences;

    public Task() {}

    public Task(String title, String description, LocalDateTime creationDate, LocalDateTime dueDate, Integer teacherId, Course course) {
        this.title = title;
        this.description = description;
        this.creationDate = creationDate;
        this.dueDate = dueDate;
        this.teacherId = teacherId;
        this.course = course;
    }

    public Integer getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public LocalDateTime getCreationDate() {
        return creationDate;
    }

    public LocalDateTime getDueDate() {
        return dueDate;
    }

    public Integer getTeacherId() {
        return teacherId;
    }

    public Course getCourse() {
        return course;
    }

    public List<TaskCompetence> getCompetences() {
        return competences;
    }
}
