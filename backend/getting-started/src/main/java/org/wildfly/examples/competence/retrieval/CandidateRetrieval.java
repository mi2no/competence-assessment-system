package org.wildfly.examples.competence.retrieval;

import jakarta.annotation.Resource;
import jakarta.enterprise.concurrent.ManagedExecutorService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.Initialized;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.wildfly.examples.competence.CompetenceIndexer;
import org.wildfly.examples.competence.CompetenceRepository;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The {@link CandidateRetriever} the application uses, chosen by {@code competence.retriever}:
 * "altNames" (one vector per competence name, {@link AltNameRetriever}) or "description"
 * (one vector per competence, {@link DescriptionRetriever}).
 *
 * <p>Groups are joined, not fused, so retrieval can be split in two without changing the result:
 * the task worker retrieves the assignment group once, when the task is created, and the artifact
 * worker retrieves the solution group for each solution.
 */
@ApplicationScoped
public class CandidateRetrieval {
    private static final Logger LOG = Logger.getLogger(CandidateRetrieval.class.getName());

    public static final String ALT_NAMES = "altNames";
    public static final String DESCRIPTION = "description";

    @Inject
    @ConfigProperty(name = "competence.retriever", defaultValue = ALT_NAMES)
    String method;

    /** Results per query and per source. */
    @Inject
    @ConfigProperty(name = "competence.retriever.top-k", defaultValue = "20")
    int topK;

    /** Candidates kept from each group (solution, assignment). */
    @Inject
    @ConfigProperty(name = "competence.retriever.per-group", defaultValue = "20")
    int perGroup;

    @Inject
    CompetenceIndexer indexer;

    @Inject
    CompetenceRepository repository;

    @Resource
    ManagedExecutorService executor;

    private volatile CandidateRetriever retriever;

    void onStartup(@Observes @Initialized(ApplicationScoped.class) Object ignored) {
        switch (method) {
            case DESCRIPTION -> retriever = new DescriptionRetriever(indexer::search, topK, perGroup);
            case ALT_NAMES -> executor.submit(this::buildAltNameIndex);
            default -> LOG.severe("Unknown competence.retriever: " + method
                    + " (known: " + ALT_NAMES + ", " + DESCRIPTION + ")");
        }
    }

    private void buildAltNameIndex() {
        try {
            final AltNameIndex index = new AltNameIndex(indexer.embeddingModel());
            index.build(repository.getAllNoLangProgWithAltNames());
            retriever = new AltNameRetriever(index, topK, perGroup);
        } catch (Exception e) {
            LOG.log(Level.SEVERE, "Building the name index failed", e);
        }
    }

    /** @throws IllegalStateException while the index is still being built, or if building it failed */
    public CandidateRetriever retriever() {
        final CandidateRetriever current = retriever;
        if (current == null) throw new IllegalStateException("Candidate retrieval (" + method + ") is not ready yet");
        return current;
    }
}
