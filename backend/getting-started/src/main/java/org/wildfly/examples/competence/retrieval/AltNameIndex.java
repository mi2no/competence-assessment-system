package org.wildfly.examples.competence.retrieval;

import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import org.wildfly.examples.competence.Competence;
import org.wildfly.examples.competence.CompetenceIndexer;

import java.nio.file.Path;
import java.util.*;
import java.util.logging.Logger;

/**
 * An index with one vector per competence name: the preferred name and each alternative name
 * (ESCO altLabels). A list of synonyms embedded as one text gives a blurred vector that matches
 * many topics weakly; one vector per name keeps each meaning sharp.
 */
public class AltNameIndex implements CompetenceSearch {
    private static final Logger LOG = Logger.getLogger(AltNameIndex.class.getName());
    private static final int BATCH_SIZE = 32;

    public static final String KIND_PREFERRED = "preferred";
    public static final String KIND_ALT = "alt";

    private final EmbeddingModel model;
    private volatile InMemoryEmbeddingStore<TextSegment> store;

    public AltNameIndex(EmbeddingModel model) {
        this.model = model;
    }

    /**
     * The texts to embed: for every competence its preferred name, then its alternative names
     * (sorted, blank ones and repeats of the preferred name left out). Each segment carries
     * {@code competenceId} and {@code kind} ({@value #KIND_PREFERRED} or {@value #KIND_ALT}).
     *
     * <p>The alternative names must be loaded: in JPA they are a lazy collection,
     * so read the competences inside a transaction or fetch them with JOIN FETCH.
     */
    public static List<TextSegment> segments(Collection<Competence> competences) {
        final List<TextSegment> segments = new ArrayList<>();
        for (Competence c : competences) {
            final String preferred = c.name.strip();
            segments.add(segment(preferred, c.id, KIND_PREFERRED));

            c.getAltNames().stream()
                    .map(String::strip)
                    .filter(alt -> !alt.isEmpty() && !alt.equalsIgnoreCase(preferred))
                    .distinct()
                    .sorted()
                    .forEach(alt -> segments.add(segment(String.format("%s (%s)", alt, preferred), c.id, KIND_ALT)));
        }
        return segments;
    }

    static TextSegment segment(String name, int competenceId, String kind) {
        return TextSegment.from(name, new Metadata().put("competenceId", competenceId).put("kind", kind));
    }

    /** Embeds the names of these competences (pass only the ones that should be searchable). */
    public void build(Collection<Competence> competences) {
        final long start = System.currentTimeMillis();
        final List<TextSegment> segments = segments(competences);
        final InMemoryEmbeddingStore<TextSegment> newStore = new InMemoryEmbeddingStore<>();

        for (int i = 0; i < segments.size(); i += BATCH_SIZE) {
            final List<TextSegment> batch = segments.subList(i, Math.min(i + BATCH_SIZE, segments.size()));
            final List<String> ids = new ArrayList<>();
            for (int j = 0; j < batch.size(); j++) ids.add("name-" + (i + j));

            final List<Embedding> embeddings = model.embedAll(batch).content();
            newStore.addAll(ids, embeddings, batch);
        }

        store = newStore;
        LOG.info("Name index built: " + segments.size() + " names of " + competences.size()
                + " competences in " + (System.currentTimeMillis() - start) + " ms");
    }

    public boolean isReady() {
        return store != null;
    }

    public void save(Path file) {
        requireStore().serializeToFile(file);
    }

    public void load(Path file) {
        store = InMemoryEmbeddingStore.fromFile(file);
    }

    /**
     * Scores every name against the query and keeps, for each competence, its best-matching name:
     * the result has one entry per competence, with that name as {@link CompetenceIndexer.Match#text()},
     * best first. Pass {@code Integer.MAX_VALUE} to get the whole catalogue ranked.
     *
     * <p>Scores are the store's relevance, (cos + 1) / 2, as in {@link CompetenceIndexer}.
     * A competence with many names has more chances to score high by accident.
     */
    @Override
    public List<CompetenceIndexer.Match> search(String query, int maxResults) {
        final InMemoryEmbeddingStore<TextSegment> current = requireStore();
        final Embedding embedded = model.embed(query).content();

        // every name: the store scores them all anyway, the limit only trims what it returns
        final var matches = current.search(EmbeddingSearchRequest.builder()
                .queryEmbedding(embedded)
                .maxResults(Integer.MAX_VALUE)
                .build()).matches();

        int maxId = 0;
        for (var m : matches) maxId = Math.max(maxId, m.embedded().metadata().getInteger("competenceId"));

        // best score and name per competence id; -1 = no name of this id
        final double[] best = new double[maxId + 1];
        final String[] bestName = new String[maxId + 1];
        Arrays.fill(best, -1);
        for (var m : matches) {
            final int id = m.embedded().metadata().getInteger("competenceId");
            if (m.score() > best[id]) {
                best[id] = m.score();
                bestName[id] = m.embedded().text();
            }
        }

        final List<CompetenceIndexer.Match> result = new ArrayList<>();
        for (int id = 0; id <= maxId; id++)
            if (best[id] >= 0) result.add(new CompetenceIndexer.Match(id, bestName[id], best[id]));
        result.sort(Comparator.comparingDouble(CompetenceIndexer.Match::score).reversed()
                .thenComparingInt(CompetenceIndexer.Match::competenceId));

        return result.size() > maxResults ? List.copyOf(result.subList(0, maxResults)) : result;
    }

    private InMemoryEmbeddingStore<TextSegment> requireStore() {
        final InMemoryEmbeddingStore<TextSegment> current = store;
        if (current == null) throw new IllegalStateException("Name index is not built or loaded");
        return current;
    }
}
