package org.wildfly.examples.competence.retrieval;

import org.wildfly.examples.competence.CompetenceIndexer;

import java.util.List;

/**
 * One embedding search over the competence catalogue.
 *
 * <p>Contract: results are sorted best first, there are at most {@code maxResults} of them,
 * and each competence appears at most once. An index with several vectors per competence
 * (e.g. one per name) must reduce them to one result per competence before limiting.
 */
@FunctionalInterface
public interface CompetenceSearch {
    List<CompetenceIndexer.Match> search(String query, int maxResults);
}
