package org.wildfly.examples.artifact;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import org.wildfly.examples.competence.Competence;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * One request per candidate ({@link CandidateAnalyzer}), with its full description. Slower than one
 * request for the whole list, but the verdict depends only on the candidate and the solution.
 */
@Named(SingleCompetenceAssessor.NAME)
@Dependent
public class SingleCompetenceAssessor implements CompetenceAssessor {
    public static final String NAME = "single";
    private static final Logger LOG = Logger.getLogger(SingleCompetenceAssessor.class.getName());

    private final CandidateAnalyzer analyzer;

    @Inject
    public SingleCompetenceAssessor(CandidateAnalyzer analyzer) {
        this.analyzer = analyzer;
    }

    /** A request that fails (or falls back) counts as not demonstrated, with "ERROR: ..." as evidence. */
    @Override
    public List<Assessment> assess(List<Competence> candidates, String assignment, String solution) {
        final List<Assessment> assessments = new ArrayList<>();
        for (Competence c : candidates) {
            Assessment assessment;
            try {
                final CandidateAnalyzer.Verdict v = analyzer.analyze(assignment, solution, competenceText(c));
                assessment = v == null
                        ? new Assessment(c.id, "ERROR: no answer (fallback)", false)
                        : new Assessment(c.id, v.evidence(), v.verdict());
            } catch (Exception e) {
                assessment = new Assessment(c.id, "ERROR: " + e, false);
            }
            if (assessment.evidence() != null && assessment.evidence().startsWith("ERROR:"))
                LOG.warning("Candidate " + c.id + " not assessed: " + assessment.evidence());
            assessments.add(assessment);
        }
        return assessments;
    }

    /** "name: full description". */
    static String competenceText(Competence c) {
        final String description = c.description == null ? "" : c.description.strip();
        return description.isEmpty() ? c.name.strip() : c.name.strip() + ": " + description;
    }
}
