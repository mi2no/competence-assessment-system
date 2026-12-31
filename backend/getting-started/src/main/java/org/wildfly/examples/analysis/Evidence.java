package org.wildfly.examples.analysis;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import org.wildfly.examples.competence.Competence;

@Entity
@Table(name = "evidence")
public class Evidence {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    private byte level; //tinyint

    @NotBlank
    private String description;

    @JsonIgnore
    @ManyToOne
    @JoinColumn(name = "competence_id")
    private Competence competence;

    @JsonIgnore
    @ManyToOne
    @JoinColumn(name = "analysis_id")
    private Analysis analysis;

    public Evidence() {}

    public Evidence(String description, byte level, Competence competence, Analysis analysis) {
        this.description = description;
        this.level = level;
        this.competence = competence;
        this.analysis = analysis;
    }

    public long getId() {
        return id;
    }

    public String getDescription() {
        return description;
    }

    public byte getLevel() {
        return level;
    }

    public Competence getCompetence() {
        return competence;
    }

    public Analysis getAnalysis() {
        return analysis;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setLevel(byte level) {
        this.level = level;
    }

    public void setCompetence(Competence competence) {
        this.competence = competence;
    }

    public void setAnalysis(Analysis analysis) {
        this.analysis = analysis;
    }
}
