package org.wildfly.examples.competence;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;

import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "competence")
public class Competence {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Integer id;

    @NotBlank
    @Column(nullable = false, name = "concept_uri")
    public String conceptUri;

    @NotBlank
    @Column(nullable = false)
    public String name;

    @JsonIgnore
    @ElementCollection
    @CollectionTable(
            name = "competence_alt_names",
            joinColumns = @JoinColumn(name = "competence_id")
    )
    @Column(name = "name")
    private Set<String> altNames = new HashSet<>();

    @NotBlank
    @Column(nullable = false, name = "skill_type")
    public String skillType;

    public String description;

    public Competence() {}

    /** ESCO alternative names (altLabels). A lazy collection: load it inside a transaction or with JOIN FETCH. */
    public Set<String> getAltNames() {
        return altNames;
    }

    public Competence(Integer id, String conceptUri, String name, String skillType, String description) {
        this.id = id;
        this.conceptUri = conceptUri;
        this.name = name;
        this.skillType = skillType;
        this.description = description;
    }
}
