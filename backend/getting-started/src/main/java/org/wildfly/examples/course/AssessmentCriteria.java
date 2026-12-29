package org.wildfly.examples.course;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "assessment_criteria")
public class AssessmentCriteria {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    private BigDecimal grade; //1, 3

    private boolean artifact;

    private String criterion;

    @JsonIgnore
    @ManyToOne
    @JoinColumn(name = "course_id")
    private Course course;

    public AssessmentCriteria() {}

    public AssessmentCriteria(BigDecimal grade, boolean artifact, String criterion, Course course) {
        this.grade = grade;
        this.artifact = artifact;
        this.criterion = criterion;
        this.course = course;
    }

    public long getId() {
        return id;
    }

    public BigDecimal getGrade() {
        return grade;
    }

    public boolean isArtifact() {
        return artifact;
    }

    public String getCriterion() {
        return criterion;
    }

    public Course getCourse() {
        return course;
    }

    public void setId(long id) {
        this.id = id;
    }

    public void setGrade(BigDecimal grade) {
        this.grade = grade;
    }

    public void setArtifact(boolean artifact) {
        this.artifact = artifact;
    }

    public void setCriterion(String criterion) {
        this.criterion = criterion;
    }

    public void setCourse(Course course) {
        this.course = course;
    }
}
