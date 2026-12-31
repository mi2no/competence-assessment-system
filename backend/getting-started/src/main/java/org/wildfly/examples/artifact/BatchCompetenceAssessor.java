package org.wildfly.examples.artifact;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import org.wildfly.examples.competence.Competence;

import java.util.List;

/**
 * All candidates in one request ({@link ArtifactAnalyzer}), each as "[id] name: first sentence".
 * Fast, but each verdict depends on the rest of the list and on the model's earlier assessments.
 */
@Named(BatchCompetenceAssessor.NAME)
@Dependent
public class BatchCompetenceAssessor implements CompetenceAssessor {
    public static final String NAME = "batch";

    private final ArtifactAnalyzer analyzer;

    @Inject
    public BatchCompetenceAssessor(ArtifactAnalyzer analyzer) {
        this.analyzer = analyzer;
    }

    /** Empty when the request failed (the analyzer's fallback returns null). */
    @Override
    public List<Assessment> assess(List<Competence> candidates, String assignment, String solution) {
        final ArtifactAnalyzer.ExtractionResult result = analyzer.analyze(candidateList(candidates), assignment, solution);
        if (result == null || result.assessments() == null) return List.of();
        return result.assessments().stream()
                .map(a -> new Assessment(a.candidate(), a.evidence(), a.verdict()))
                .toList();
    }

    /** One line per candidate: "[id] name: first sentence of the description". */
    static String candidateList(List<Competence> candidates) {
        final StringBuilder s = new StringBuilder();
        for (Competence c : candidates) {
            s.append('[').append(c.id).append("] ").append(c.name.strip());
            final String first = firstSentence(c.description);
            if (!first.isEmpty()) s.append(": ").append(first);
            s.append('\n');
        }
        return s.toString();
    }

    static String firstSentence(String text) {
        if (text == null || text.isBlank()) return "";
        final String first = text.strip().split("(?<=[.!?])\\s+", 2)[0];
        return first.length() > 200 ? first.substring(0, 200) + "..." : first;
    }
}
