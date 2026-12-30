package org.wildfly.examples.artifact;

import dev.langchain4j.invocation.InvocationParameters;
import dev.langchain4j.service.AiServices;
import org.wildfly.examples.artifact.BenchModels.Stats;
import org.wildfly.examples.artifact.BenchSamples.Sample;
import org.wildfly.examples.competence.BenchCompetenceIndex;
import org.wildfly.examples.competence.Competence;
import org.wildfly.examples.competence.retrieval.*;
import org.wildfly.examples.course.AssessmentCriteria;
import org.wildfly.examples.task.AssignmentDescriber;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Runs the analysis flow against local sample solutions and Ollama models, without WildFly:
 * <ol>
 *   <li>{@link ArtifactDescriber} describes the solution, {@link AssignmentDescriber} describes the assignment
 *       and lists its skills,</li>
 *   <li>each {@link CandidateRetriever} picks candidate competences from the catalogue,</li>
 *   <li>{@link ArtifactAnalyzer} checks every retriever's candidates against the solution,</li>
 *   <li>with {@code -Dbench.course=N}, {@link CriterionAnalyzer} checks every criterion of that course
 *       (assessment_criteria) that can be judged from an artifact.</li>
 * </ol>
 * Uses the real prompts, tools, storage and indexes.
 *
 * <p>Samples directory layout (one subdirectory per sample):
 * <pre>
 * samples/
 *   bst/
 *     assignment.txt      task description
 *     solution/           solution files (or solution.zip instead)
 *     expected.txt        optional: competences that should be found, one name or id per line
 * </pre>
 *
 * <p>Model settings come from the describer-model and artifact-analyzer entries in
 * microprofile-config.properties; any of them can be overridden with a system property of the
 * same name, e.g. {@code -Ddev.langchain4j.cdi.plugin.describer-model.config.num-ctx=16384}.
 *
 * <p>Other options:
 * <ul>
 *   <li>{@code -Dbench.runs=N} repeats per sample,</li>
 *   <li>{@code -Dbench.retrievers=description,altNames} which retrievers to compare (default description),</li>
 *   <li>{@code -Dbench.analyze=false} stops after retrieval, without the analyzer,</li>
 *   <li>{@code -Dbench.jsonSchema=false} analyzers without structured outputs: the JSON format is only
 *       described in the prompt (by langchain4j) instead of enforced by Ollama,</li>
 *   <li>{@code -Dbench.course=N} id of the course whose assessment criteria are checked (default: none),</li>
 *   <li>{@code -Dbench.analysis=batch,single} analysis modes (default both): all candidates in one request
 *       ({@link ArtifactAnalyzer}, as in the application) or one request per candidate ({@link CandidateAnalyzer}),</li>
 *   <li>{@code -Dbench.topK=N} results per query and per source (default 20),</li>
 *   <li>{@code -Dbench.perGroup=N} candidates kept from the solution and from the assignment (default 20),</li>
 *   <li>{@code -Dbench.log=true} logs HTTP requests/responses,</li>
 *   <li>{@code -Dbench.competences=false} skips retrieval and analysis,</li>
 *   <li>{@code -Dbench.env=path} database settings file (default config/.env), see {@link BenchCompetenceIndex}.</li>
 * </ul>
 *
 * <p>Results are printed and saved to {@code <samples>/results/<timestamp>.md}.
 */
public class DescriberBench {

    /** One generation run: a model, a sample and the texts it produced. */
    static final class Result {
        final String model;
        final Sample sample;
        final int run;
        long millis;
        Stats stats;
        String solutionDescription;
        String assignmentDescription;
        String assignmentSkills;
        /** By retriever name, in the order of -Dbench.retrievers. */
        final Map<String, Retrieval> retrievals = new LinkedHashMap<>();
        /** The course criteria checked against the solution; null without -Dbench.course. */
        CriteriaCheck criteria;

        Result(String model, Sample sample, int run) {
            this.model = model;
            this.sample = sample;
            this.run = run;
        }

        RetrievalInput input() {
            return new RetrievalInput(sample.assignment(), assignmentDescription, assignmentSkills, solutionDescription);
        }
    }

    /** How the analyzer is asked: the {@link CompetenceAssessor} implementations of the application. */
    static final String BATCH = BatchCompetenceAssessor.NAME;
    static final String SINGLE = SingleCompetenceAssessor.NAME;

    /** One retriever's candidates for a result, and the analyzer's verdicts on them. */
    static final class Retrieval {
        final CandidateRetriever retriever;
        Candidates candidates;
        String error;
        /** By analysis mode, in the order of -Dbench.analysis. */
        final Map<String, Analysis> analyses = new LinkedHashMap<>();

        Retrieval(CandidateRetriever retriever) {
            this.retriever = retriever;
        }

        List<Integer> ids() {
            return candidates == null ? List.of() : candidates.ids();
        }
    }

    /** The verdicts of one analysis mode on one retriever's candidates. */
    static final class Analysis {
        final String mode;
        /** As the assessor returned them; null when it threw. */
        List<CompetenceAssessor.Assessment> assessments;
        String error;
        long millis;
        Stats stats;

        Analysis(String mode) {
            this.mode = mode;
        }

        /** Verdicts "demonstrated" whose id was a candidate, each id once, as ArtifactAnalysisWorker keeps them. */
        List<CompetenceAssessor.Assessment> accepted(List<Integer> ids) {
            if (assessments == null) return List.of();
            final Set<Integer> seen = new HashSet<>();
            return assessments.stream()
                    .filter(a -> a.demonstrated() && ids.contains(a.competenceId()) && seen.add(a.competenceId()))
                    .toList();
        }

        /** Single mode: requests that failed (assessed as not demonstrated, evidence "ERROR: ..."). */
        long failed() {
            return assessments == null ? 0 : assessments.stream()
                    .filter(a -> a.evidence() != null && a.evidence().startsWith("ERROR:")).count();
        }
    }

    /** One criterion's verdict; evidence starts with "ERROR:" when the request failed. */
    record CriterionVerdict(AssessmentCriteria criterion, String evidence, boolean met) {}

    /**
     * Every criterion of the course, the ones judged from an artifact each in its own request,
     * with no retrieval: a course has few criteria.
     */
    static final class CriteriaCheck {
        final long courseId;
        /** All criteria of the course, including those not judged from an artifact. */
        final List<AssessmentCriteria> criteria;
        final List<CriterionVerdict> verdicts = new ArrayList<>();
        long millis;
        Stats stats;

        CriteriaCheck(long courseId, List<AssessmentCriteria> criteria) {
            this.courseId = courseId;
            this.criteria = criteria;
        }

        Optional<CriterionVerdict> verdict(AssessmentCriteria c) {
            return verdicts.stream().filter(v -> v.criterion() == c).findFirst();
        }

        long failed() {
            return verdicts.stream().filter(v -> v.evidence() != null && v.evidence().startsWith("ERROR:")).count();
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("Usage: DescriberBench <samples-dir> <model> [<model> ...]");
            System.exit(1);
        }

        final Path samplesDir = Path.of(args[0]).toAbsolutePath();
        final List<String> models = Arrays.asList(args).subList(1, args.length);
        final int runs = Integer.getInteger("bench.runs", 1);
        final boolean log = Boolean.getBoolean("bench.log");
        final Properties config = BenchModels.loadConfig();

        final ArtifactStorage storage = new ArtifactStorage();
        storage.dir = Files.createTempDirectory("describer-bench").toString();
        storage.init();

        final ArtifactTools tools = new ArtifactTools();
        tools.storage = storage;

        final List<Sample> samples = BenchSamples.load(samplesDir, storage);
        if (samples.isEmpty()) {
            System.err.println("No samples found in " + samplesDir);
            System.exit(1);
        }

        final BenchCompetenceIndex.Loaded catalogue = loadCatalogue(samplesDir, samples);
        final List<CandidateRetriever> retrievers = catalogue == null ? List.of() : createRetrievers(catalogue);
        final Long courseId = Long.getLong("bench.course");
        final List<AssessmentCriteria> criteria = courseId == null ? null : loadCriteria(courseId);
        final boolean analyze = Boolean.parseBoolean(System.getProperty("bench.analyze", "true"));

        final List<Result> results = describe(models, samples, runs, config, tools, log);

        // after all descriptions, so Ollama does not swap the chat and embedding models on every run
        if (catalogue != null) {
            retrieve(results, retrievers, catalogue.competences());
            if (analyze) analyze(results, config, tools, catalogue.competences(), log);
        }
        // last, with the analyzer model still loaded
        if (criteria != null && analyze) checkCriteria(results, courseId, criteria, config, tools, log);

        final Path report = BenchReport.write(samplesDir, results, config,
                catalogue == null ? null : catalogue.competences(), retrievers);
        System.out.println("\nReport: " + report);
    }

    // ---------------------------------------------------------------- catalogue and retrievers

    static BenchCompetenceIndex.Loaded loadCatalogue(Path samplesDir, List<Sample> samples) {
        if (!Boolean.parseBoolean(System.getProperty("bench.competences", "true"))) return null;

        final BenchCompetenceIndex.Loaded catalogue;
        try {
            catalogue = BenchCompetenceIndex.load(samplesDir.resolve(".cache"));
        } catch (Exception e) {
            System.err.println("Competence catalogue not available, retrieval skipped: " + e);
            System.err.println("(-Dbench.competences=false skips it without this message)");
            return null;
        }

        // typos in expected.txt would silently lower the score, so report them up front
        for (Sample sample : samples) {
            for (String expected : sample.expected()) {
                if (catalogue.competences().values().stream().noneMatch(c -> BenchSamples.matches(expected, c)))
                    System.err.printf("%s/expected.txt: \"%s\" is not in the catalogue%n", sample.name(), expected);
            }
        }
        return catalogue;
    }

    static List<AssessmentCriteria> loadCriteria(long courseId) {
        try {
            final List<AssessmentCriteria> criteria = BenchCompetenceIndex.loadCriteria(courseId);
            if (criteria.isEmpty()) {
                System.err.println("Course " + courseId + " has no assessment criteria, criteria check skipped");
                return null;
            }
            return criteria;
        } catch (Exception e) {
            System.err.println("Assessment criteria not available, criteria check skipped: " + e);
            return null;
        }
    }

    /** The retrievers named in -Dbench.retrievers; add a case here for a new method. */
    static List<CandidateRetriever> createRetrievers(BenchCompetenceIndex.Loaded catalogue) throws Exception {
        final int topK = Integer.getInteger("bench.topK", 20);
        final int perGroup = Integer.getInteger("bench.perGroup", 20);

        final List<CandidateRetriever> retrievers = new ArrayList<>();
        for (String name : System.getProperty("bench.retrievers", "description").split(",")) {
            switch (name.strip()) {
                case "description" -> retrievers.add(
                        new DescriptionRetriever(catalogue.indexer()::search, topK, perGroup));
                case "altNames" -> retrievers.add(
                        new AltNameRetriever(BenchCompetenceIndex.loadAltNameIndex(catalogue), topK, perGroup));
                case "" -> {}
                default -> throw new IllegalArgumentException("Unknown retriever: " + name
                        + " (known: description, altNames)");
            }
        }
        return retrievers;
    }

    // ---------------------------------------------------------------- steps

    /** Generates the texts; models in the outer loop, so Ollama loads each model only once. */
    static List<Result> describe(List<String> models, List<Sample> samples, int runs, Properties config,
                                 ArtifactTools tools, boolean log) {
        final List<Result> results = new ArrayList<>();
        for (String model : models) {
            final Stats stats = new Stats();
            final ArtifactDescriber describer = AiServices.builder(ArtifactDescriber.class)
                    .chatModel(BenchModels.build(config, BenchModels.DESCRIBER, model, stats, log, false))
                    .tools(tools)
                    .build();
            final AssignmentDescriber assignmentDescriber = AiServices.builder(AssignmentDescriber.class)
                    .chatModel(BenchModels.build(config, BenchModels.DESCRIBER, model, stats, log, false))
                    .build();

            for (Sample sample : samples) {
                for (int run = 1; run <= runs; run++) {
                    BenchReport.heading("%s | %s | run %d", model, sample.name(), run);
                    final Result r = new Result(model, sample, run);
                    stats.reset();
                    final long start = System.currentTimeMillis();

                    r.solutionDescription = orError(() -> describer.describe(sample.assignment(), sample.structure(),
                            InvocationParameters.from(Map.of("uuid", sample.uuid()))));
                    r.assignmentDescription = orError(() -> assignmentDescriber.describe(sample.assignment()));
                    r.assignmentSkills = orError(() -> assignmentDescriber.listSkills(sample.assignment()));

                    r.millis = System.currentTimeMillis() - start;
                    r.stats = stats.copy();
                    results.add(r);

                    System.out.println(BenchReport.generationSummary(r, config));
                    System.out.println(r.solutionDescription);
                }
            }
        }
        return results;
    }

    static void retrieve(List<Result> results, List<CandidateRetriever> retrievers, Map<Integer, Competence> competences) {
        for (Result r : results) {
            for (CandidateRetriever retriever : retrievers) {
                final Retrieval x = new Retrieval(retriever);
                try {
                    x.candidates = retriever.retrieve(r.input());
                } catch (Exception e) {
                    x.error = e.toString();
                }
                r.retrievals.put(retriever.name(), x);

                BenchReport.heading("%s | %s | %s | run %d", retriever.name(), r.model, r.sample.name(), r.run);
                System.out.println(BenchReport.retrievalSummary(r, x, competences));
            }
        }
    }

    /** The modes named in -Dbench.analysis (default both). */
    static List<String> analysisModes() {
        final List<String> modes = new ArrayList<>();
        for (String mode : System.getProperty("bench.analysis", BATCH + "," + SINGLE).split(",")) {
            switch (mode.strip()) {
                case BATCH, SINGLE -> modes.add(mode.strip());
                case "" -> {}
                default -> throw new IllegalArgumentException("Unknown analysis mode: " + mode
                        + " (known: " + BATCH + ", " + SINGLE + ")");
            }
        }
        return modes;
    }

    /**
     * Each result is analyzed by the model that described it, once per retriever and analysis mode.
     * Both modes use the same chat model settings, so Ollama keeps one model loaded.
     */
    static void analyze(List<Result> results, Properties config, ArtifactTools tools,
                        Map<Integer, Competence> competences, boolean log) {
        final List<String> modes = analysisModes();
        final Map<String, Map<String, CompetenceAssessor>> assessorsByModel = new HashMap<>();
        final Stats stats = new Stats();

        for (Result r : results) {
            final Map<String, CompetenceAssessor> assessors = assessorsByModel.computeIfAbsent(r.model,
                    model -> createAssessors(config, model, stats, log));
            final String solution = BenchSamples.solutionText(tools, r.sample);

            for (Retrieval x : r.retrievals.values()) {
                if (x.candidates == null) continue;

                for (String mode : modes) {
                    BenchReport.heading("analysis %s | %s | %s | %s | run %d",
                            x.retriever.name(), mode, r.model, r.sample.name(), r.run);
                    final Analysis a = new Analysis(mode);
                    stats.reset();
                    final long start = System.currentTimeMillis();

                    try {
                        // the original assignment, as ArtifactAnalysisWorker passes it
                        a.assessments = assessors.get(mode).assess(
                                x.ids().stream().map(competences::get).toList(), r.sample.assignment(), solution);
                    } catch (Exception e) {
                        a.error = e.toString();
                    }

                    a.millis = System.currentTimeMillis() - start;
                    a.stats = stats.copy();
                    x.analyses.put(mode, a);

                    System.out.println(BenchReport.analysisSummary(x, a, config));
                }
            }
        }
    }

    /**
     * The application's assessors over AI services built here instead of by CDI (so without its
     * timeout, retry and fallback: a failure shows up as an error in the report).
     */
    static Map<String, CompetenceAssessor> createAssessors(Properties config, String model, Stats stats, boolean log) {
        final ArtifactAnalyzer batch = AiServices.builder(ArtifactAnalyzer.class)
                .chatModel(BenchModels.build(config, BenchModels.ANALYZER, model, stats, log, true))
                .build();
        final CandidateAnalyzer single = AiServices.builder(CandidateAnalyzer.class)
                .chatModel(BenchModels.build(config, BenchModels.ANALYZER, model, stats, log, true))
                .build();
        return Map.of(BATCH, new BatchCompetenceAssessor(batch), SINGLE, new SingleCompetenceAssessor(single));
    }

    /**
     * Checks the course criteria against each result's solution with {@link CriterionAnalyzer}.
     */
    static void checkCriteria(List<Result> results, long courseId, List<AssessmentCriteria> criteria,
                              Properties config, ArtifactTools tools, boolean log) {
        final Map<String, CriterionAnalyzer> analyzers = new HashMap<>();
        final Stats stats = new Stats();

        for (Result r : results) {
            final CriterionAnalyzer analyzer = analyzers.computeIfAbsent(r.model, model ->
                    AiServices.builder(CriterionAnalyzer.class)
                            .chatModel(BenchModels.build(config, BenchModels.ANALYZER, model, stats, log, true))
                            .build());
            final String solution = BenchSamples.solutionText(tools, r.sample);

            BenchReport.heading("criteria | course %d | %s | %s | run %d", courseId, r.model, r.sample.name(), r.run);
            final CriteriaCheck check = new CriteriaCheck(courseId, criteria);
            stats.reset();
            final long start = System.currentTimeMillis();

            for (AssessmentCriteria c : criteria) {
                if (!c.isArtifact()) continue;
                try {
                    final CriterionAnalyzer.Verdict v = analyzer.analyze(r.sample.assignment(), solution, c.getCriterion());
                    check.verdicts.add(v == null
                            ? new CriterionVerdict(c, "ERROR: no answer", false)
                            : new CriterionVerdict(c, v.evidence(), v.met()));
                } catch (Exception e) {
                    check.verdicts.add(new CriterionVerdict(c, "ERROR: " + e, false));
                }
            }

            check.millis = System.currentTimeMillis() - start;
            check.stats = stats.copy();
            r.criteria = check;
            System.out.println(BenchReport.criteriaSummary(check, config));
        }
    }

    // ---------------------------------------------------------------- helpers

    interface Generation {
        String get() throws Exception;
    }

    static String orError(Generation generation) {
        try {
            return generation.get();
        } catch (Exception e) {
            return "ERROR: " + e;
        }
    }
}
