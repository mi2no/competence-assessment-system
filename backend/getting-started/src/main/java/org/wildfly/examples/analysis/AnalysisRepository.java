package org.wildfly.examples.analysis;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;
import org.wildfly.examples.artifact.Artifact;
import org.wildfly.examples.competence.Competence;
import org.wildfly.examples.course.AssessmentCriteria;

import java.time.LocalDateTime;

@ApplicationScoped
public class AnalysisRepository {

    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public Analysis create(Artifact artifact, String description) {
        final Analysis analysis = new Analysis();
        analysis.setCreationDate(LocalDateTime.now());
        analysis.setArtifact(artifact);
        analysis.setDescription(description);

        em.persist(analysis);
        return analysis;
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public Evidence createEvidence(Analysis analysis, Competence competence, String description) {
        final Evidence evidence = new Evidence();
        evidence.setCompetence(competence);
        evidence.setDescription(description);
        evidence.setAnalysis(analysis);
        evidence.setLevel((byte)1);

        em.persist(evidence);
        return evidence;
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public CriteriaEvidence createCriteriaEvidence(Analysis analysis, AssessmentCriteria criteria,
                                                   boolean met, String description) {
        final CriteriaEvidence evidence = new CriteriaEvidence(met, description,
                em.getReference(AssessmentCriteria.class, criteria.getId()),
                em.getReference(Analysis.class, analysis.getId()));

        em.persist(evidence);
        return evidence;
    }
}