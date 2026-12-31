package org.wildfly.examples.competence.retrieval;

import org.wildfly.examples.competence.CompetenceIndexer.Match;

import java.util.*;

/**
 * Retrieval in three steps, over any {@link CompetenceSearch}:
 * <ol>
 *   <li>each {@link Source} gives one ranked list of topK (a split source fuses its parts with RRF,
 *       weight 1 each, over up to {@code queryLimit} results per part),</li>
 *   <li>within each {@link Source.Group}, the lists are fused with weighted RRF and the top {@code perGroup} kept,</li>
 *   <li>the groups are joined: a competence from either group is a candidate.</li>
 * </ol>
 * Groups are joined rather than fused, so a competence the solution shows but the assignment
 * does not mention keeps its place.
 */
public class FusionRetriever implements CandidateRetriever {
    /** The usual RRF constant. With lists of 20, rank barely matters; a smaller value favours the top. */
    public static final int RRF_K = 60;

    private final String name;
    private final CompetenceSearch search;
    private final List<Source> sources;
    private final int queryLimit;
    private final int topK;
    private final int perGroup;

    /** Each query returns topK results. */
    public FusionRetriever(String name, CompetenceSearch search, List<Source> sources, int topK, int perGroup) {
        this(name, search, sources, topK, topK, perGroup);
    }

    /**
     * @param queryLimit results per single query; {@code Integer.MAX_VALUE} ranks the whole catalogue,
     *                   so the parts of a split source are fused before anything is cut off
     * @param topK       length of each source's list, after its parts are fused
     * @param perGroup   candidates kept from each group
     */
    public FusionRetriever(String name, CompetenceSearch search, List<Source> sources,
                           int queryLimit, int topK, int perGroup) {
        this.name = name;
        this.search = search;
        this.sources = List.copyOf(sources);
        this.queryLimit = queryLimit;
        this.topK = topK;
        this.perGroup = perGroup;
    }

    @Override
    public String name() {
        return name;
    }

    public List<Source> sources() {
        return sources;
    }

    @Override
    public Candidates retrieve(RetrievalInput input) {
        final Map<String, List<Match>> lists = new LinkedHashMap<>();
        for (Source s : sources) lists.put(s.name(), rankedList(s, input));

        final Map<Source.Group, Map<Integer, Double>> fusedByGroup = new EnumMap<>(Source.Group.class);
        for (Source s : sources) {
            if (s.weight() <= 0) continue; // searched for the report only
            rrf(lists.get(s.name()), fusedByGroup.computeIfAbsent(s.group(), g -> new HashMap<>()), s.weight());
        }

        final Map<Integer, Candidates.Candidate> joined = new HashMap<>();
        for (var group : fusedByGroup.entrySet()) {
            for (var e : top(group.getValue(), perGroup)) {
                final var candidate = new Candidates.Candidate(e.getKey(), e.getValue(), EnumSet.of(group.getKey()));
                joined.merge(e.getKey(), candidate, (a, b) -> {
                    final Set<Source.Group> groups = EnumSet.copyOf(a.groups());
                    groups.addAll(b.groups());
                    return new Candidates.Candidate(a.competenceId(), Math.max(a.score(), b.score()), groups);
                });
            }
        }

        final List<Candidates.Candidate> candidates = joined.values().stream()
                .sorted(Comparator.comparingDouble(Candidates.Candidate::score).reversed()
                        .thenComparingInt(Candidates.Candidate::competenceId))
                .toList();
        return new Candidates(candidates, lists);
    }

    /** One list per source; for a split source the RRF of its parts, keeping the best-matching text. */
    List<Match> rankedList(Source source, RetrievalInput input) {
        final List<String> queries = source.queries(input);
        if (queries.isEmpty()) return List.of();
        if (source.split() == Source.Split.WHOLE)
            return search.search(queries.get(0), queryLimit).stream().limit(topK).toList();

        final Map<Integer, Double> fused = new HashMap<>();
        final Map<Integer, Match> best = new HashMap<>();
        for (String query : queries) {
            final List<Match> matches = search.search(query, queryLimit);
            rrf(matches, fused, 1);
            for (Match m : matches) best.merge(m.competenceId(), m, (a, b) -> a.score() >= b.score() ? a : b);
        }
        return top(fused, topK).stream()
                .map(e -> new Match(e.getKey(), best.get(e.getKey()).text(), e.getValue()))
                .toList();
    }

    /** Adds weight / (k + rank) for every match; rank is 1-based, a missing competence adds nothing. */
    static void rrf(List<Match> ranked, Map<Integer, Double> into, double weight) {
        for (int i = 0; i < ranked.size(); i++)
            into.merge(ranked.get(i).competenceId(), weight / (RRF_K + i + 1), Double::sum);
    }

    /** Highest scores first; ties by id, so the order does not depend on hash order. */
    static List<Map.Entry<Integer, Double>> top(Map<Integer, Double> scores, int limit) {
        return scores.entrySet().stream()
                .sorted(Map.Entry.<Integer, Double>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(limit)
                .toList();
    }
}
