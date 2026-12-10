package org.wildfly.examples.analysis;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;

@Path("/api/analysis")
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
    public Response getAnalysisEvidence(@PathParam("id") int id) {
        final List<Evidence> evidences =
                em.createQuery("SELECT e FROM evidence e JOIN FETCH analysis, Competence WHERE e.analysis.id = :id", Evidence.class)
                        .setParameter("id", id).getResultList();

        final List<EvidenceDTO> evidenceDTOS = evidences.stream()
                .map(e ->
                        new EvidenceDTO(e.getDescription(), e.getCompetence().id, e.getCompetence().name)
                ).toList();

        return Response.ok().entity(evidenceDTOS).build();
    }
}
