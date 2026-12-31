package org.wildfly.examples.competence.retrieval;

/**
 * Finds the catalogue competences worth checking for one solution.
 * Implementations differ in the index they search and the queries they send;
 * the analyzer then decides which candidates the solution demonstrates.
 */
public interface CandidateRetriever {

    /** Short name for reports and the bench's -Dbench.retrievers option. */
    String name();

    Candidates retrieve(RetrievalInput input);

    /**
     * Whether a match's text is the name that matched (worth showing in reports),
     * rather than the whole indexed entry.
     */
    default boolean matchesByName() {
        return false;
    }
}
