package org.wildfly.examples.competence;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import org.wildfly.examples.competence.retrieval.AltNameIndex;
import org.wildfly.examples.course.AssessmentCriteria;
import org.wildfly.examples.course.Course;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.*;

/**
 * Competence catalogue and embedding indexes for benchmarks, without WildFly.
 *
 * <p>Competences and their alternative names are read from MariaDB with plain JDBC. Connection
 * settings come from {@code config/.env} (path can be changed with {@code -Dbench.env=...});
 * environment variables with the same names (MARIADB_HOST, MARIADB_PORT, MARIADB_DATABASE,
 * MARIADB_USER, MARIADB_PASSWORD) take precedence.
 *
 * <p>Indexes are built by the real {@link CompetenceIndexer} and {@link AltNameIndex}, then cached
 * as JSON. Each cache file name contains a hash of the embedding model and the exact embedded
 * texts, so any change to the catalogue or to what gets embedded produces a new index.
 */
public final class BenchCompetenceIndex {

    /**
     * @param competences every competence by id, including the ones not indexed (for names in reports)
     * @param indexed     the searchable ones, see {@link CompetenceIndexer#isIndexed}
     * @param indexer     the description index, ready to search
     */
    public record Loaded(Map<Integer, Competence> competences, List<Competence> indexed,
                         CompetenceIndexer indexer, Path cacheDir) {}

    private BenchCompetenceIndex() {}

    public static Loaded load(Path cacheDir) throws Exception {
        final List<Competence> all = loadFromDb();
        if (all.isEmpty()) throw new IllegalStateException("The competence table is empty");

        final List<Competence> indexed = all.stream().filter(CompetenceIndexer::isIndexed).toList();

        final CompetenceIndexer indexer = new CompetenceIndexer();
        // every repository method the indexer calls must be overridden: em is null outside WildFly
        indexer.repository = new CompetenceRepository() {
            @Override
            public List<Competence> getAll() {
                return all;
            }

            @Override
            public List<Competence> getAllNoLangProg() {
                return indexed;
            }
        };

        final List<String> texts = indexed.stream().map(c -> c.id + "\t" + CompetenceIndexer.indexText(c)).toList();
        final Path cache = cacheDir.resolve("competence-index-" + hash(indexer.modelName, texts) + ".json");
        if (Files.isRegularFile(cache)) {
            indexer.store = InMemoryEmbeddingStore.fromFile(cache);
            System.out.printf("Competence index: loaded from %s%n", cache);
        } else {
            System.out.printf("Competence index: embedding %d of %d competences with %s (only on the first run)...%n",
                    indexed.size(), all.size(), indexer.modelName);
            indexer.rebuild();
            if (indexer.store == null) throw new IllegalStateException("Building the competence index failed, see the log above");

            Files.createDirectories(cacheDir);
            ((InMemoryEmbeddingStore<TextSegment>) indexer.store).serializeToFile(cache);
            System.out.println("Competence index cached in " + cache);
        }

        final Map<Integer, Competence> byId = new LinkedHashMap<>();
        for (Competence c : all) byId.put(c.id, c);
        return new Loaded(byId, indexed, indexer, cacheDir);
    }

    /** The name index of the searchable competences, with the description index's embedding model. */
    public static AltNameIndex loadAltNameIndex(Loaded catalogue) throws Exception {
        final AltNameIndex index = new AltNameIndex(catalogue.indexer().embeddingModel);

        final List<String> texts = AltNameIndex.segments(catalogue.indexed()).stream()
                .map(s -> s.metadata().getInteger("competenceId") + "\t" + s.metadata().getString("kind") + "\t" + s.text())
                .toList();
        final Path cache = catalogue.cacheDir().resolve(
                "altname-index-" + hash(catalogue.indexer().modelName, texts) + ".json");

        if (Files.isRegularFile(cache)) {
            index.load(cache);
            System.out.printf("Name index: loaded from %s%n", cache);
        } else {
            System.out.printf("Name index: embedding %d names of %d competences with %s (only on the first run)...%n",
                    texts.size(), catalogue.indexed().size(), catalogue.indexer().modelName);
            index.build(catalogue.indexed());

            Files.createDirectories(catalogue.cacheDir());
            index.save(cache);
            System.out.println("Name index cached in " + cache);
        }
        return index;
    }

    /** The assessment criteria of a course, by grade, then id. */
    public static List<AssessmentCriteria> loadCriteria(long courseId) throws Exception {
        final Course course = new Course();
        course.setId(courseId);

        final List<AssessmentCriteria> criteria = new ArrayList<>();
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id, grade, artifact, criterion FROM assessment_criteria WHERE course_id = ? ORDER BY grade, id")) {
            statement.setLong(1, courseId);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    final AssessmentCriteria c = new AssessmentCriteria(rs.getBigDecimal("grade"),
                            rs.getBoolean("artifact"), rs.getString("criterion"), course);
                    c.setId(rs.getLong("id"));
                    criteria.add(c);
                }
            }
        }
        return criteria;
    }

    private static Connection connect() throws Exception {
        final Map<String, String> cfg = dbConfig();
        final String url = "jdbc:mariadb://%s:%s/%s".formatted(
                cfg.getOrDefault("MARIADB_HOST", "localhost"),
                cfg.getOrDefault("MARIADB_PORT", "3306"),
                require(cfg, "MARIADB_DATABASE"));
        return DriverManager.getConnection(url, require(cfg, "MARIADB_USER"), cfg.getOrDefault("MARIADB_PASSWORD", ""));
    }

    static List<Competence> loadFromDb() throws Exception {
        final Map<Integer, Competence> byId = new LinkedHashMap<>();
        try (Connection connection = connect();
             Statement statement = connection.createStatement()) {

            try (ResultSet rs = statement.executeQuery(
                    "SELECT id, concept_uri, name, skill_type, description FROM competence ORDER BY id")) {
                while (rs.next()) {
                    final Competence c = new Competence(rs.getInt("id"), rs.getString("concept_uri"),
                            rs.getString("name"), rs.getString("skill_type"), rs.getString("description"));
                    byId.put(c.id, c);
                }
            }

            // same table as the @ElementCollection in Competence
            try (ResultSet rs = statement.executeQuery("SELECT competence_id, name FROM competence_alt_names")) {
                while (rs.next()) {
                    final Competence c = byId.get(rs.getInt("competence_id"));
                    if (c != null && rs.getString("name") != null) c.getAltNames().add(rs.getString("name"));
                }
            }
        }
        return new ArrayList<>(byId.values());
    }

    static Map<String, String> dbConfig() throws IOException {
        final Map<String, String> cfg = new HashMap<>();

        final Path envFile = Path.of(System.getProperty("bench.env", "config/.env"));
        if (Files.isRegularFile(envFile)) {
            for (String line : Files.readAllLines(envFile, StandardCharsets.UTF_8)) {
                line = line.strip();
                final int eq = line.indexOf('=');
                if (line.isEmpty() || line.startsWith("#") || eq < 0) continue;

                String value = line.substring(eq + 1).strip();
                if (value.length() >= 2 && (value.startsWith("\"") && value.endsWith("\"")
                        || value.startsWith("'") && value.endsWith("'")))
                    value = value.substring(1, value.length() - 1);
                cfg.put(line.substring(0, eq).strip(), value);
            }
        }

        System.getenv().forEach((k, v) -> {
            if (k.startsWith("MARIADB_")) cfg.put(k, v);
        });
        return cfg;
    }

    private static String require(Map<String, String> cfg, String key) {
        final String value = cfg.get(key);
        if (value == null || value.isBlank())
            throw new IllegalStateException(key + " is not set (config/.env or environment variable)");
        return value;
    }

    /** Hash of the model and the exact embedded texts (with ids), for cache file names. */
    private static String hash(String model, List<String> texts) throws Exception {
        final MessageDigest digest = MessageDigest.getInstance("SHA-256");
        digest.update(model.getBytes(StandardCharsets.UTF_8));
        for (String text : texts) digest.update(("\n" + text).getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest.digest()).substring(0, 16);
    }
}
