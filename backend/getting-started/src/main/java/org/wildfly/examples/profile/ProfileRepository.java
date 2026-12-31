package org.wildfly.examples.profile;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import java.time.LocalDateTime;
import java.util.List;

@ApplicationScoped
public class ProfileRepository {

    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    public record CompetenceProgress (
            int competenceId,
            String competenceName,
            long artifactCount,
            @JsonFormat(shape = JsonFormat.Shape.STRING)
            LocalDateTime firstEvidence,
            @JsonFormat(shape = JsonFormat.Shape.STRING)
            LocalDateTime lastEvidence
    ) {}

    public List<CompetenceProgress> competenceProgress(long userId) {
        return em.createQuery("""     
            SELECT new org.wildfly.examples.profile.ProfileRepository$CompetenceProgress(
                    c.id, c.name, COUNT(distinct a.id), MIN(a.date), MAX(a.date)
            )
            FROM Evidence e
            JOIN e.analysis an
            JOIN an.artifact a
            JOIN e.competence c
            WHERE a.userId = :userId
            GROUP BY c.id, c.name
            ORDER BY count(distinct a.id) desc, c.name
        """, CompetenceProgress.class)
                .setParameter("userId", userId).getResultList();
    }
}
