package org.wildfly.examples.artifact;

import org.wildfly.examples.competence.Competence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Sample solutions on disk, stored in an {@link ArtifactStorage} like uploaded artifacts. */
final class BenchSamples {

    /**
     * @param solution the solution files as text, as ArtifactAnalysisWorker passes them to the describer and the analyzer
     * @param expected  lines of expected.txt: competence names or ids
     */
    record Sample(String name, String assignment, UUID uuid, String solution, List<String> expected) {
        boolean expects(Competence c) {
            return c != null && expected.stream().anyMatch(e -> matches(e, c));
        }
    }

    private BenchSamples() {}

    static boolean matches(String expected, Competence c) {
        return expected.equals(String.valueOf(c.id)) || expected.equalsIgnoreCase(c.name.strip());
    }

    /** Every subdirectory with assignment.txt and solution/ or solution.zip; results/ and dot-dirs are skipped. */
    static List<Sample> load(Path samplesDir, ArtifactStorage storage) throws IOException {
        final List<Sample> samples = new ArrayList<>();
        final List<Path> dirs;
        try (Stream<Path> list = Files.list(samplesDir)) {
            dirs = list.filter(Files::isDirectory)
                    .filter(d -> {
                        final String name = d.getFileName().toString();
                        return !name.equals("results") && !name.startsWith(".");
                    })
                    .sorted()
                    .toList();
        }

        for (Path dir : dirs) {
            final Path assignment = dir.resolve("assignment.txt");
            final Path zip = dir.resolve("solution.zip");
            final Path solution = dir.resolve("solution");
            final Path expected = dir.resolve("expected.txt");

            if (!Files.isRegularFile(assignment)) {
                System.err.println("Skipping " + dir.getFileName() + ": no assignment.txt");
                continue;
            }

            final UUID uuid = UUID.randomUUID();
            final Path target = storage.root.resolve(uuid + ".zip");
            if (Files.isRegularFile(zip)) Files.copy(zip, target);
            else if (Files.isDirectory(solution)) zipDirectory(solution, target);
            else {
                System.err.println("Skipping " + dir.getFileName() + ": no solution/ or solution.zip");
                continue;
            }

            final List<String> expectedCompetences = Files.isRegularFile(expected)
                    ? Files.readAllLines(expected, StandardCharsets.UTF_8).stream()
                        .map(String::strip)
                        .filter(l -> !l.isEmpty() && !l.startsWith("#"))
                        .toList()
                    : List.of();

            samples.add(new Sample(dir.getFileName().toString(),
                    Files.readString(assignment, StandardCharsets.UTF_8), uuid, storage.solutionText(uuid),
                    expectedCompetences));
        }
        return samples;
    }

    private static void zipDirectory(Path dir, Path target) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(target));
             Stream<Path> walk = Files.walk(dir)) {
            for (Path file : walk.filter(Files::isRegularFile).sorted().toList()) {
                zip.putNextEntry(new ZipEntry(dir.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, zip);
                zip.closeEntry();
            }
        }
    }
}
