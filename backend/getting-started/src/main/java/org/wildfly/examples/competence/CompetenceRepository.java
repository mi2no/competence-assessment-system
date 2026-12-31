package org.wildfly.examples.competence;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import java.util.List;

@ApplicationScoped
public class CompetenceRepository {

    @PersistenceContext(name = "getting-started-PU")
    EntityManager em;

    public List<Competence> getAll() {
        return em.createQuery("SELECT c FROM Competence c", Competence.class).getResultList();
    }

    public List<Competence> getAllNoLangProg() {
        // "<>" alone would also drop rows with a null skill type (NULL <> 'lang' is not true in SQL)
        return em.createQuery("SELECT c FROM Competence c WHERE c.skillType NOT IN (:type1, :type2)",
                        Competence.class)
                .setParameter("type1", "lang").setParameter("type2", "prog").getResultList();
    }

    /** As {@link #getAllNoLangProg()}, with the alternative names loaded (they are a lazy collection). */
    public List<Competence> getAllNoLangProgWithAltNames() {
        return em.createQuery("SELECT DISTINCT c FROM Competence c LEFT JOIN FETCH c.altNames"
                                + " WHERE c.skillType NOT IN (:type1, :type2)", Competence.class)
                .setParameter("type1", "lang").setParameter("type2", "prog").getResultList();
    }
}
