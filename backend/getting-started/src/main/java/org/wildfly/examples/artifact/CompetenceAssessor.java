package org.wildfly.examples.artifact;

import org.wildfly.examples.competence.Competence;

import java.util.List;

/**
 * Decides which candidate competences a solution demonstrates. Implementations differ in how they ask
 * the model; {@link ArtifactAnalysisWorker} picks one by the {@code artifact.assessment} config property
 * (its {@code @Named} value), and the bench builds them directly to compare them.
 */
public interface CompetenceAssessor {

    /** One verdict. {@code evidence} is the model's justification, "none" when it gave none. */
    record Assessment(int competenceId, String evidence, boolean demonstrated) {}

    /**
     * @param candidates competences to check, most relevant first
     * @param assignment the task description, as context
     * @param solution   the solution's files, as text
     * @return the verdicts as the model gave them: callers keep the demonstrated ones whose id is
     *         a candidate, each once (a model asked about a list may skip, repeat or invent ids)
     */
    List<Assessment> assess(List<Competence> candidates, String assignment, String solution);
}
