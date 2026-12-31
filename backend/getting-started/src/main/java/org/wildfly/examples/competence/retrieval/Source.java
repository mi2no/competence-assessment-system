package org.wildfly.examples.competence.retrieval;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/**
 * One way of querying the catalogue: which text to use, how to split it into queries,
 * with which instruction, and how much the resulting list counts in the fusion.
 *
 * @param name        shown in reports
 * @param group       sources are fused within their group only; groups are joined afterwards
 * @param weight      RRF weight within the group; 0 means "search and report, but do not fuse"
 * @param split       WHOLE gives one query, LINES and SENTENCES give one query per part,
 *                    whose results are fused with RRF into one list
 * @param instruction qwen3-embedding task instruction, or null to send the text as it is (e.g. for bge-m3)
 * @param text        picks the text from the input
 */
public record Source(
        String name,
        Group group,
        double weight,
        Split split,
        String instruction,
        Function<RetrievalInput, String> text
) {
    /** Where the evidence comes from: the student's solution, or what the assignment expects. */
    public enum Group { SOLUTION, ASSIGNMENT }

    public enum Split { WHOLE, LINES, SENTENCES }

    /** The queries to send: empty if the text is missing or a failed generation ("ERROR: ..."). */
    public List<String> queries(RetrievalInput input) {
        final String t = text.apply(input);
        if (t == null || t.isBlank() || t.startsWith("ERROR:")) return List.of();

        final String[] parts = switch (split) {
            case WHOLE -> new String[]{t};
            case LINES -> t.split("\\R");
            case SENTENCES -> t.split("(?<=[.!?])\\s+");
        };
        return Arrays.stream(parts)
                .map(String::strip)
                .filter(p -> !p.isEmpty())
                .map(p -> instruction == null ? p : "Instruct:" + instruction + "\nQuery:" + p)
                .toList();
    }
}
