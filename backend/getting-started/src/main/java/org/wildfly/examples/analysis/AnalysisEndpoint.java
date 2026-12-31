package org.wildfly.examples.analysis;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Response;
import org.wildfly.examples.auth.CurrentUser;
import org.wildfly.examples.auth.Roles;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.ws.rs.core.MediaType;
import org.wildfly.examples.user.User;

import java.util.List;

@Path("/api/analysis")
@RolesAllowed(Roles.USER)
public class AnalysisEndpoint {
    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    @Inject
    CurrentUser currentUser;

    @Inject
    AnalysisRepository repository;

    public record EvidenceDTO (
            String description,
            int competenceId,
            String competenceName
    ) {}

    @GET
    @Path("/{id}/evidence")
    @Produces(MediaType.APPLICATION_JSON)
    public List<EvidenceDTO> getAnalysisEvidence(@PathParam("id") long analysisId) {
        if (!repository.canAccess(analysisId, em.find(User.class, currentUser.id()))) throw new ForbiddenException();

        return em.createQuery("""
                SELECT new org.wildfly.examples.analysis.AnalysisEndpoint$EvidenceDTO(
                        e.description, c.id, c.name
                )
                FROM Evidence e
                JOIN e.competence c
                WHERE e.analysis.id = :id
                """, EvidenceDTO.class)
                .setParameter("id", analysisId)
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
    public List<CriteriaEvidenceDTO> getAnalysisCriteriaEvidence(@PathParam("id") long analysisId) {
        if (!repository.canAccess(analysisId, em.find(User.class, currentUser.id()))) throw new ForbiddenException();

        return em.createQuery("""
                SELECT new org.wildfly.examples.analysis.AnalysisEndpoint$CriteriaEvidenceDTO(
                    ce.description, ce.met, c.id, c.criterion
                )
                FROM CriteriaEvidence ce
                JOIN ce.criteria c
                WHERE ce.analysis.id = :id
                """, CriteriaEvidenceDTO.class)
                .setParameter("id", analysisId)
                .getResultList();
    }
}
