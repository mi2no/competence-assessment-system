package org.wildfly.examples.analysis;

import jakarta.annotation.security.RolesAllowed;
import org.wildfly.examples.auth.Roles;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;

@Path("/api/analysis")
@RolesAllowed({Roles.STUDENT, Roles.TEACHER})
public class AnalysisEndpoint {
    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    public record EvidenceDTO (
            String description,
            int competenceId,
            String competenceName
    ) {}

    @GET
    @Path("/{id}/evidence")
    @Produces(MediaType.APPLICATION_JSON)
    public List<EvidenceDTO> getAnalysisEvidence(@PathParam("id") int id) {
        return em.createQuery("""
                SELECT new org.wildfly.examples.analysis.AnalysisEndpoint$EvidenceDTO(
                        e.description, c.id, c.name
                )
                FROM Evidence e
                JOIN e.competence c
                WHERE e.analysis.id = :id
                """, EvidenceDTO.class)
                .setParameter("id", id)
                .getResultList();
    }

    public record CriteriaEvidenceDTO (
            String description,
            boolean met,
            long criteriaId,
            String criterion
    ) {}

    @GET
    @Path("/{id}/criteria_evidence")
    @Produces(MediaType.APPLICATION_JSON)
    public List<CriteriaEvidenceDTO> getAnalysisCriteriaEvidence(@PathParam("id") int id) {
        return em.createQuery("""
                SELECT new org.wildfly.examples.analysis.AnalysisEndpoint$CriteriaEvidenceDTO(
                    ce.description, ce.met, c.id, c.criterion
                )
                FROM CriteriaEvidence ce
                JOIN ce.criteria c
                WHERE ce.analysis.id = :id
                """, CriteriaEvidenceDTO.class)
                .setParameter("id", id)
                .getResultList();
    }
}
