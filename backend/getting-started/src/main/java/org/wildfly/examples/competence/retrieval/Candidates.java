package org.wildfly.examples.competence.retrieval;

import org.wildfly.examples.competence.CompetenceIndexer;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The result of candidate retrieval.
 *
 * @param candidates the competences to pass to the analyzer, best first
 * @param sources    every source's ranked list, by source name, in the retriever's order;
 *                   kept for reports and debugging
 */
public record Candidates(
        List<Candidate> candidates,
        Map<String, List<CompetenceIndexer.Match>> sources
) {
    /**
     * @param score  the fused score in the group that proposed it (the higher one if both did);
     *               only good for ordering, not comparable between retrievers
     * @param groups the groups whose top list contains the competence
     */
    public record Candidate(int competenceId, double score, Set<Source.Group> groups) {}

    public List<Integer> ids() {
        return candidates.stream().map(Candidate::competenceId).toList();
    }
}
