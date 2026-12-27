package org.wildfly.examples.competence.retrieval;

import java.util.List;

/**
 * Candidates from {@link AltNameIndex}: one vector per competence name instead of one per competence.
 * The fusion is the same as in {@link DescriptionRetriever}, except that each query ranks the whole
 * catalogue: the parts of a split source (e.g. description lines) are fused over full rankings,
 * and only the fused list is cut to topK.
 */
public final class AltNameRetriever extends FusionRetriever {

    // TODO instructions written for names rather than catalogue entries,
    //  e.g. "retrieve the names of skills or knowledge areas that ..."; for now the same as the description index
    public static final List<Source> SOURCES = DescriptionRetriever.SOURCES;

    public AltNameRetriever(AltNameIndex index, int topK, int perGroup) {
        super("altNames", index, SOURCES, Integer.MAX_VALUE, topK, perGroup);
    }

    @Override
    public boolean matchesByName() {
        return true;
    }
}
