package org.wildfly.examples.course;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import org.wildfly.examples.user.SourceType;
import org.wildfly.examples.user.User;

import java.util.List;
import java.util.Set;

@Entity
@Table(name = "course")
public class Course {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @ManyToOne
    @JoinColumn(name = "source_type_id")
    private SourceType sourceType;

    @NotBlank
    @Column(name = "source_id")
    private String sourceId;

    @JsonIgnore
    @OneToMany(mappedBy = "course")
    private Set<CourseMember> members;

    @JsonIgnore
    @OneToMany(mappedBy = "course")
    private List<AssessmentCriteria> assessmentCriteria;

    public Course() {}

    public Course(SourceType sourceType, String sourceId, List<AssessmentCriteria> assessmentCriteria) {
        this.sourceType = sourceType;
        this.sourceId = sourceId;
        this.assessmentCriteria = assessmentCriteria;
    }

    public long getId() {
        return id;
    }

    public SourceType getSourceType() {
        return sourceType;
    }

    public String getSourceId() {
        return sourceId;
    }

    public Set<CourseMember> getMembers() {
        return members;
    }

    public List<AssessmentCriteria> getAssessmentCriteria() {
        return assessmentCriteria;
    }

    public void setId(long id) {
        this.id = id;
    }

    public void setSourceType(SourceType sourceType) {
        this.sourceType = sourceType;
    }

    public void setSourceId(String sourceId) {
        this.sourceId = sourceId;
    }

    public void setAssessmentCriteria(List<AssessmentCriteria> assessmentCriteria) {
        this.assessmentCriteria = assessmentCriteria;
    }
}
