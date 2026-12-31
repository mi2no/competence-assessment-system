package org.wildfly.examples.artifact;

import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.StreamingOutput;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

@ApplicationScoped
public class ArtifactStorage {

    @Inject
    @ConfigProperty(name = "artifact.dir")
    String dir;

    Path root;

    public record FileData(
            String name,
            InputStream stream
    ) {}

    @PostConstruct
    void init() {
        root = Path.of(dir);
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create artifact dir: " + root, e);
        }
    }

    public UUID store(List<FileData> files) throws IOException {
        final UUID id = UUID.randomUUID();
        final String name = id + ".zip";

        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(root.resolve(name)))) {

            for (final var entry : files)
                try (final InputStream in = entry.stream()) {
                    zip.putNextEntry(new ZipEntry(entry.name()));

                    in.transferTo(zip);

                    zip.closeEntry();
                }
        }

        return id;
    }

    public record FileInfo (
            String name,
            long size
    ) {}

    public List<FileInfo> getStructure(UUID artifactId) {
        final File file = root.resolve(artifactId + ".zip").toFile();

        if (!file.exists()) return null;

        try (final ZipFile zip = new ZipFile(file)) {
            final List<FileInfo> result = new ArrayList<>();
            final Enumeration<? extends  ZipEntry> en = zip.entries();

            while (en.hasMoreElements()) {
                final var entry = en.nextElement();

                result.add(new FileInfo(entry.getName(), entry.getSize()));
            }

            return result;
        }
        catch (IOException e) {
            e.printStackTrace();
        }

        return null;
    }

    /** The largest part of one file put into a prompt; the rest is cut off. */
    public static final int MAX_FILE_BYTES = 50_000;

    /**
     * All text files of an artifact, each under a "=== path ===" header: the solution as the describer
     * and the analyzer get it. Directories and binary files are skipped, files over
     * {@link #MAX_FILE_BYTES} are cut off.
     */
    public String solutionText(UUID artifactId) throws IOException {
        final File file = root.resolve(artifactId + ".zip").toFile();
        if (!file.exists()) throw new FileNotFoundException("No artifact " + artifactId);

        final StringBuilder s = new StringBuilder();
        try (final ZipFile zip = new ZipFile(file)) {
            for (final ZipEntry entry : Collections.list(zip.entries())) {
                if (entry.isDirectory()) continue;

                final byte[] bytes;
                try (final InputStream in = zip.getInputStream(entry)) {
                    bytes = in.readNBytes(MAX_FILE_BYTES + 1);
                }
                if (isBinary(bytes)) continue;

                final boolean truncated = bytes.length > MAX_FILE_BYTES;
                s.append("=== ").append(entry.getName()).append(" ===\n")
                        .append(new String(bytes, 0, Math.min(bytes.length, MAX_FILE_BYTES),
                                StandardCharsets.UTF_8).stripTrailing())
                        .append(truncated ? "\n[... file truncated to " + MAX_FILE_BYTES + " bytes]" : "")
                        .append("\n\n");
            }
        }
        return s.toString();
    }

    /** A NUL byte among the first bytes: text files, UTF-8 included, have none. */
    private static boolean isBinary(byte[] bytes) {
        for (int i = 0; i < Math.min(bytes.length, 8000); i++)
            if (bytes[i] == 0) return true;
        return false;
    }

    public record StoredFileData (
            InputStream stream,
            long size
    ) {}

    public StoredFileData getFile(UUID artifactId, String path) throws IOException {
        final File file = root.resolve(artifactId + ".zip").toFile();
        if (!file.exists()) return null;

        final ZipFile zip = new ZipFile(file);          // bez try-with-resources
        try {
            final ZipEntry entry = zip.getEntry(path);
            if (entry == null || entry.isDirectory()) {
                zip.close();
                return null;
            }

            final InputStream in = new FilterInputStream(zip.getInputStream(entry)) {
                @Override
                public void close() throws IOException {
                    try { super.close(); } finally { zip.close(); }   // zamyka wpis i całe archiwum
                }
            };
            return new StoredFileData(in, entry.getSize());
        } catch (IOException | RuntimeException e) {
            zip.close();                                 // błąd przed oddaniem strumienia → sprzątamy sami
            throw e;
        }
    }

}
