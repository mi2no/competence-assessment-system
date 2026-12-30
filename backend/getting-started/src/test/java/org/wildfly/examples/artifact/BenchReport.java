package org.wildfly.examples.artifact;

import org.wildfly.examples.artifact.DescriberBench.Analysis;
import org.wildfly.examples.artifact.DescriberBench.CriteriaCheck;
import org.wildfly.examples.artifact.DescriberBench.CriterionVerdict;
import org.wildfly.examples.artifact.DescriberBench.Result;
import org.wildfly.examples.artifact.DescriberBench.Retrieval;
import org.wildfly.examples.competence.Competence;
import org.wildfly.examples.competence.CompetenceIndexer.Match;
import org.wildfly.examples.competence.retrieval.CandidateRetriever;
import org.wildfly.examples.competence.retrieval.Candidates;
import org.wildfly.examples.competence.retrieval.FusionRetriever;
import org.wildfly.examples.competence.retrieval.Source;
import org.wildfly.examples.course.AssessmentCriteria;

import java.io.IOException;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Console summaries and the markdown report. Tables mark competences listed in expected.txt with ✓. */
final class BenchReport {

    private BenchReport() {}

    static void heading(String format, Object... args) {
        System.out.printf("\033[1m\033[32m%n=== " + format + " ===%n\033[0m", args);
    }

    // ---------------------------------------------------------------- generation

    static String generationSummary(Result r, Properties config) {
        final List<String> warnings = new ArrayList<>();
        if (r.solutionDescription.startsWith("ERROR:")) warnings.add("solution description failed");
        if (r.assignmentDescription.startsWith("ERROR:")) warnings.add("assignment description failed");
        if (r.assignmentSkills.startsWith("ERROR:")) warnings.add("skill list failed");
        warnings.addAll(BenchModels.warnings(r.stats, config, BenchModels.DESCRIBER, true));

        final var s = r.stats;
        return String.format("time %.1fs | requests %d | readFile %d | peak prompt %d tok | output %d tok%s",
                r.millis / 1000.0, s.requests, s.toolCalls, s.peakInputTokens, s.totalOutputTokens,
                warnings.isEmpty() ? "" : " | WARN: " + String.join(", ", warnings));
    }

    // ---------------------------------------------------------------- retrieval

    /** Candidate counts and how many expected competences made it, with their ranks. */
    static String retrievalSummary(Result r, Retrieval x, Map<Integer, Competence> competences) {
        if (x.error != null) return "ERROR: " + x.error;

        final List<Candidates.Candidate> candidates = x.candidates.candidates();
        final long both = candidates.stream().filter(c -> c.groups().size() > 1).count();
        final long solution = candidates.stream().filter(c -> c.groups().equals(Set.of(Source.Group.SOLUTION))).count();
        final StringBuilder s = new StringBuilder(String.format(
                "candidates %d (solution only %d, assignment only %d, both %d)",
                candidates.size(), solution, candidates.size() - solution - both, both));

        final List<String> expected = r.sample.expected();
        if (!expected.isEmpty()) {
            final List<Integer> ids = x.ids();
            final List<String> found = new ArrayList<>();
            final List<String> missing = new ArrayList<>();
            for (String e : expected) {
                int rank = 0;
                for (int i = 0; i < ids.size() && rank == 0; i++)
                    if (BenchSamples.matches(e, competences.get(ids.get(i)))) rank = i + 1;
                if (rank > 0) found.add(e + " #" + rank);
                else missing.add(e);
            }
            s.append(String.format(" | expected among candidates %d/%d", found.size(), expected.size()));
            if (!found.isEmpty()) s.append(" | found: ").append(String.join("; ", found));
            if (!missing.isEmpty()) s.append(" | missing: ").append(String.join("; ", missing));
        }
        return s.toString();
    }

    /**
     * Every competence in any source list: candidates first in their order, then the rest.
     * Each source cell shows the score and the rank in that source's list.
     */
    static String retrievalTable(Result r, Retrieval x, Map<Integer, Competence> competences) {
        if (x.candidates == null) return "";
        final Map<String, List<Match>> sources = x.candidates.sources();
        final Map<String, Double> weights = weights(x.retriever);

        // id -> source -> 1-based rank, and the first matched name (for name indexes)
        final Map<Integer, Map<String, Integer>> ranks = new LinkedHashMap<>();
        final Map<Integer, String> via = new HashMap<>();
        for (var source : sources.entrySet()) {
            final List<Match> list = source.getValue();
            for (int i = 0; i < list.size(); i++) {
                ranks.computeIfAbsent(list.get(i).competenceId(), k -> new HashMap<>()).put(source.getKey(), i + 1);
                if (list.get(i).text() != null && !list.get(i).text().isBlank())
                    via.putIfAbsent(list.get(i).competenceId(), list.get(i).text());
            }
        }

        final List<Integer> ids = x.ids();
        final List<Integer> rows = new ArrayList<>(ids);
        ranks.keySet().stream()
                .filter(id -> !ids.contains(id))
                .sorted(Comparator.comparingInt(id -> ranks.get(id).values().stream().min(Integer::compare).orElse(999)))
                .forEach(rows::add);

        final StringBuilder t = new StringBuilder("| cand | from |");
        for (String name : sources.keySet())
            t.append(' ').append(name).append(weights.containsKey(name) ? " (w " + weights.get(name) + ")" : "").append(" |");
        if (x.retriever.matchesByName()) t.append(" matched name |");
        t.append(" competence |\n|---:|:---:|");
        t.append("---:|".repeat(sources.size()));
        if (x.retriever.matchesByName()) t.append("---|");
        t.append("---|\n");

        final Map<Integer, Candidates.Candidate> byId = new HashMap<>();
        for (var c : x.candidates.candidates()) byId.put(c.competenceId(), c);

        for (int id : rows) {
            final Candidates.Candidate c = byId.get(id);
            t.append("| ").append(c == null ? "" : String.valueOf(ids.indexOf(id) + 1))
                    .append(" | ").append(c == null ? "" : groups(c.groups()));
            for (var source : sources.entrySet()) {
                final Integer rank = ranks.getOrDefault(id, Map.of()).get(source.getKey());
                t.append(" | ").append(rank == null ? ""
                        : String.format(Locale.ROOT, "%.3f #%d", source.getValue().get(rank - 1).score(), rank));
            }
            if (x.retriever.matchesByName()) t.append(" | ").append(via.getOrDefault(id, ""));
            t.append(" | ").append(name(r, competences.get(id), id)).append(" |\n");
        }
        return t.toString();
    }

    private static Map<String, Double> weights(CandidateRetriever retriever) {
        final Map<String, Double> weights = new HashMap<>();
        if (retriever instanceof FusionRetriever fusion)
            for (Source s : fusion.sources()) weights.put(s.name(), s.weight());
        return weights;
    }

    private static String groups(Set<Source.Group> groups) {
        return (groups.contains(Source.Group.SOLUTION) ? "S" : "") + (groups.contains(Source.Group.ASSIGNMENT) ? "A" : "");
    }

    private static String name(Result r, Competence c, int id) {
        return (r.sample.expects(c) ? "✓ " : "") + (c == null ? "?" : c.name.strip()) + " (" + id + ")";
    }

    // ---------------------------------------------------------------- analysis

    /**
     * Time, tokens and counts. "prompt" is the largest request, "prompt total" the sum over all requests:
     * in single mode a total far below requests × prompt means Ollama reused the cached prefix.
     */
    static String analysisSummary(Retrieval x, Analysis an, Properties config) {
        final List<String> warnings = new ArrayList<>(BenchModels.warnings(an.stats, config, BenchModels.ANALYZER, false));
        if (an.error != null) warnings.add("error: " + an.error);
        if (an.failed() > 0) warnings.add(an.failed() + " requests failed");

        String counts = "";
        if (an.assessments != null) {
            final List<CompetenceAssessor.Assessment> all = an.assessments;
            final List<Integer> ids = x.ids();
            final Set<Integer> assessed = new HashSet<>();
            for (var a : all) assessed.add(a.competenceId());
            final long unknown = assessed.stream().filter(id -> !ids.contains(id)).count();
            final long skipped = ids.stream().filter(id -> !assessed.contains(id)).count();
            // single mode asks for "none" on every rejection; these show how well the model keeps to it
            final long rejectedWithEvidence = all.stream().filter(a -> !a.demonstrated() && !isNone(a.evidence())).count();
            final long acceptedWithoutEvidence = all.stream().filter(a -> a.demonstrated() && isNone(a.evidence())).count();
            counts = String.format(" | candidates %d | assessed %d | demonstrated %d"
                            + " | rejected with evidence %d | accepted without evidence %d",
                    ids.size(), all.size(), an.accepted(ids).size(), rejectedWithEvidence, acceptedWithoutEvidence);
            if (all.size() != assessed.size()) warnings.add((all.size() - assessed.size()) + " ids assessed twice");
            if (unknown > 0) warnings.add(unknown + " ids not among candidates");
            if (skipped > 0) warnings.add(skipped + " candidates not assessed");
        }

        final var s = an.stats;
        return String.format("time %.1fs | requests %d | prompt %d tok | prompt total %d tok | output %d tok | reasoned %d%s%s",
                an.millis / 1000.0, s.requests, s.peakInputTokens, s.totalInputTokens, s.totalOutputTokens, s.reasoned, counts,
                warnings.isEmpty() ? "" : " | WARN: " + String.join(", ", warnings));
    }

    private static boolean isNone(String evidence) {
        return evidence == null || evidence.isBlank() || evidence.strip().replaceAll("[.\"']", "").equalsIgnoreCase("none");
    }

    /** Verdicts of all modes side by side, in the candidates' order; "≠" marks a disagreement. */
    static String analysisComparison(Result r, Retrieval x, Map<Integer, Competence> competences) {
        final List<Analysis> analyses = new ArrayList<>(x.analyses.values());
        final List<Map<Integer, Boolean>> verdicts = new ArrayList<>();
        for (Analysis an : analyses) {
            final Map<Integer, Boolean> v = new HashMap<>();
            if (an.assessments != null)
                for (var a : an.assessments) v.putIfAbsent(a.competenceId(), a.demonstrated());
            verdicts.add(v);
        }

        final StringBuilder t = new StringBuilder("| cand |");
        for (Analysis an : analyses) t.append(' ').append(an.mode).append(" |");
        t.append(" | competence |\n|---:|").append(":---:|".repeat(analyses.size())).append(":---:|---|\n");

        final List<Integer> ids = x.ids();
        int differ = 0;
        for (int i = 0; i < ids.size(); i++) {
            final int id = ids.get(i);
            t.append("| ").append(i + 1).append(" |");
            final Set<Boolean> seen = new HashSet<>();
            for (Map<Integer, Boolean> v : verdicts) {
                final Boolean verdict = v.get(id);
                seen.add(verdict);
                t.append(' ').append(verdict == null ? "-" : verdict ? "**yes**" : "no").append(" |");
            }
            if (seen.size() > 1) differ++;
            t.append(seen.size() > 1 ? " ≠ |" : "  |").append(' ').append(name(r, competences.get(id), id)).append(" |\n");
        }
        return t.append(String.format("%nverdicts differ for %d of %d candidates%n", differ, ids.size())).toString();
    }

    /** Every assessment in the model's order. */
    static String analysisTable(Result r, Retrieval x, Analysis an, Map<Integer, Competence> competences) {
        if (an.assessments == null) return "(no result)\n";

        final List<Integer> ids = x.ids();
        final StringBuilder t = new StringBuilder("| cand | demonstrated | competence | evidence |\n|---:|:---:|---|---|\n");
        for (var a : an.assessments) {
            final int rank = ids.indexOf(a.competenceId()) + 1;
            t.append("| ").append(rank == 0 ? "-" : String.valueOf(rank))
                    .append(" | ").append(a.demonstrated() ? "**yes**" : "no")
                    .append(" | ").append(name(r, competences.get(a.competenceId()), a.competenceId()))
                    .append(" | ").append(a.evidence() == null ? "" : a.evidence().replace("|", "\\|").replace("\n", " "))
                    .append(" |\n");
        }

        if (!r.sample.expected().isEmpty()) {
            final List<String> missing = r.sample.expected().stream()
                    .filter(e -> an.accepted(ids).stream().noneMatch(a -> {
                        final Competence c = competences.get(a.competenceId());
                        return c != null && BenchSamples.matches(e, c);
                    }))
                    .toList();
            t.append(String.format("%nexpected demonstrated %d/%d%s%n",
                    r.sample.expected().size() - missing.size(), r.sample.expected().size(),
                    missing.isEmpty() ? "" : " | missing: " + String.join("; ", missing)));
        }
        return t.toString();
    }

    // ---------------------------------------------------------------- criteria

    static String criteriaSummary(CriteriaCheck check, Properties config) {
        final List<String> warnings = new ArrayList<>(BenchModels.warnings(check.stats, config, BenchModels.ANALYZER, false));
        if (check.failed() > 0) warnings.add(check.failed() + " requests failed");

        final long met = check.verdicts.stream().filter(CriterionVerdict::met).count();
        final long rejectedWithEvidence = check.verdicts.stream().filter(v -> !v.met() && !isNone(v.evidence())).count();
        final var s = check.stats;
        return String.format("time %.1fs | requests %d | prompt %d tok | prompt total %d tok | output %d tok | reasoned %d"
                        + " | criteria %d | judged from the artifact %d | met %d | rejected with evidence %d%s",
                check.millis / 1000.0, s.requests, s.peakInputTokens, s.totalInputTokens, s.totalOutputTokens, s.reasoned,
                check.criteria.size(), check.verdicts.size(), met, rejectedWithEvidence,
                warnings.isEmpty() ? "" : " | WARN: " + String.join(", ", warnings));
    }

    /** Every criterion of the course by grade; "n/a" for those not judged from an artifact. */
    static String criteriaTable(CriteriaCheck check) {
        final StringBuilder t = new StringBuilder("| id | grade | met | criterion | evidence |\n|---:|:---:|:---:|---|---|\n");
        for (AssessmentCriteria c : check.criteria) {
            final Optional<CriterionVerdict> v = check.verdict(c);
            t.append("| ").append(c.getId())
                    .append(" | ").append(c.getGrade() == null ? "" : c.getGrade().setScale(1, RoundingMode.HALF_UP))
                    .append(" | ").append(v.isEmpty() ? "n/a" : v.get().met() ? "**yes**" : "no")
                    .append(" | ").append(c.getCriterion() == null ? "" : c.getCriterion().replace("|", "\\|"))
                    .append(" | ").append(v.map(CriterionVerdict::evidence).orElse("")
                            .replace("|", "\\|").replace("\n", " "))
                    .append(" |\n");
        }
        return t.toString();
    }

    // ---------------------------------------------------------------- report

    static Path write(Path samplesDir, List<Result> results, Properties config,
                      Map<Integer, Competence> competences, List<CandidateRetriever> retrievers) throws IOException {
        final StringBuilder md = new StringBuilder();
        md.append("# Describer bench ").append(LocalDateTime.now().withNano(0)).append("\n\nConfig:\n\n");

        for (String prefix : List.of(BenchModels.DESCRIBER, BenchModels.ANALYZER)) {
            final String name = prefix.equals(BenchModels.DESCRIBER) ? "describer" : "analyzer";
            config.stringPropertyNames().stream()
                    .filter(k -> k.startsWith(prefix))
                    .filter(k -> !k.endsWith("model-name") && !k.contains(".log-") && !k.endsWith("supported-capabilities"))
                    .sorted()
                    .forEach(k -> md.append("- ").append(name).append(' ').append(k.substring(prefix.length()))
                            .append(" = ").append(config.getProperty(k)).append('\n'));
        }
        md.append("- retrieval = ").append(competences == null ? "off"
                : retrievers.stream().map(CandidateRetriever::name).toList()
                  + ", top " + Integer.getInteger("bench.topK", 20) + " per query"
                  + ", " + Integer.getInteger("bench.perGroup", 20) + " per group").append('\n');
        if (competences != null && Boolean.parseBoolean(System.getProperty("bench.analyze", "true")))
            md.append("- analysis = ").append(DescriberBench.analysisModes())
                    .append(BenchModels.jsonSchema() ? ", JSON schema enforced" : ", JSON format in the prompt only").append('\n');
        if (Long.getLong("bench.course") != null)
            md.append("- criteria = course ").append(Long.getLong("bench.course")).append('\n');

        // grouped by sample, so models and runs can be compared side by side
        final Map<String, List<Result>> bySample = new LinkedHashMap<>();
        for (Result r : results) bySample.computeIfAbsent(r.sample.name(), k -> new ArrayList<>()).add(r);

        for (var entry : bySample.entrySet()) {
            md.append("\n## ").append(entry.getKey()).append("\n");
            for (Result r : entry.getValue()) {
                md.append("\n### ").append(r.model).append(" (run ").append(r.run).append(")\n\n")
                        .append(generationSummary(r, config)).append("\n\n")
                        .append("#### Assignment description\n\n```\n").append(r.assignmentDescription.strip()).append("\n```\n\n")
                        .append("#### Assignment skills\n\n```\n").append(r.assignmentSkills.strip()).append("\n```\n\n")
                        .append("#### Solution description\n\n```\n").append(r.solutionDescription.strip()).append("\n```\n");

                if (competences != null) appendCompetences(md, r, competences, config);
                if (r.criteria != null) {
                    md.append("\n#### Criteria: course ").append(r.criteria.courseId).append("\n\n")
                            .append(criteriaSummary(r.criteria, config)).append("\n\n")
                            .append(criteriaTable(r.criteria));
                }
            }
        }

        final Path dir = samplesDir.resolve("results");
        Files.createDirectories(dir);
        final Path file = dir.resolve(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".md");
        Files.writeString(file, md, StandardCharsets.UTF_8);
        return file;
    }

    private static void appendCompetences(StringBuilder md, Result r, Map<Integer, Competence> competences, Properties config) {
        for (Retrieval x : r.retrievals.values()) {
            md.append("\n#### Candidates: ").append(x.retriever.name()).append("\n\n")
                    .append(retrievalSummary(r, x, competences)).append("\n\n")
                    .append(retrievalTable(r, x, competences));
            for (Analysis an : x.analyses.values()) {
                md.append("\n#### Analysis: ").append(x.retriever.name()).append(", ").append(an.mode).append("\n\n")
                        .append(analysisSummary(x, an, config)).append("\n\n")
                        .append(analysisTable(r, x, an, competences));
            }
            if (x.analyses.size() > 1) {
                md.append("\n#### Verdicts compared: ").append(x.retriever.name()).append("\n\n")
                        .append(analysisComparison(r, x, competences));
            }
        }
    }
}
