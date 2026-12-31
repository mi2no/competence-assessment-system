package org.wildfly.examples.analysis;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import org.wildfly.examples.course.AssessmentCriteria;

/**
 * The analyzer's verdict on one assessment criterion for an analysed solution: met, or rejected
 * with a reason. Plain rejections, without a reason, are not stored.
 */
@Entity
@Table(name = "criteria_evidence")
public class CriteriaEvidence {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    private boolean met;

    @NotBlank
    private String description;

    @JsonIgnore
    @ManyToOne
    @JoinColumn(name = "assessment_criteria_id")
    private AssessmentCriteria criteria;

    @JsonIgnore
    @ManyToOne
    @JoinColumn(name = "analysis_id")
    private Analysis analysis;

    public CriteriaEvidence() {}

    public CriteriaEvidence(boolean met, String description, AssessmentCriteria criteria, Analysis analysis) {
        this.met = met;
        this.description = description;
        this.criteria = criteria;
        this.analysis = analysis;
    }

    public long getId() {
        return id;
    }

    public boolean isMet() {
        return met;
    }

    public String getDescription() {
        return description;
    }

    public AssessmentCriteria getCriteria() {
        return criteria;
    }

    public Analysis getAnalysis() {
        return analysis;
    }

    public void setMet(boolean met) {
        this.met = met;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setCriteria(AssessmentCriteria criteria) {
        this.criteria = criteria;
    }

    public void setAnalysis(Analysis analysis) {
        this.analysis = analysis;
    }
}
