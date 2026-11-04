package ca.streetwatch;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Read-only validation of the baseline-v1 archive written by SnapshotStore. */
public final class SnapshotLoader {
    private static final Set<String> ENTRIES = Set.of("permits.csv", "impacts.csv", "metadata.properties");
    private static final int MAX_METADATA_BYTES = 64 * 1024;

    public record Result(Optional<ImportResult> data, List<Diagnostic> diagnostics) {
        public Result {
            diagnostics = List.copyOf(diagnostics);
        }

        public boolean valid() {
            return data.isPresent() && data.get().valid()
                    && diagnostics.stream().noneMatch(d -> d.severity() == Diagnostic.Severity.ERROR);
        }
    }

    public Result load(Path path) {
        List<Diagnostic> diagnostics = new ArrayList<>();
        try {
            if (Files.size(path) > 2L * CsvImporter.MAX_CSV_BYTES + 1024 * 1024) {
                throw new IOException("Baseline archive exceeds the 41 MiB size limit.");
            }
            return loadArchive(path, diagnostics);
        } catch (IOException | IllegalArgumentException | DateTimeParseException ex) {
            diagnostics.add(new Diagnostic(Diagnostic.Severity.ERROR, "baseline", 0,
                    "INVALID_BASELINE", String.valueOf(ex.getMessage())));
            return new Result(Optional.empty(), diagnostics);
        }
    }

    private Result loadArchive(Path path, List<Diagnostic> diagnostics) throws IOException {
        try (ZipFile zip = new ZipFile(path.toFile())) {
            Set<String> names = new HashSet<>();
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory() || !ENTRIES.contains(entry.getName()) || !names.add(entry.getName())) {
                    throw new IOException("Unexpected or duplicate archive entry: " + entry.getName());
                }
            }
            if (!names.equals(ENTRIES)) {
                throw new IOException("Baseline must contain exactly permits.csv, impacts.csv and metadata.properties.");
            }
            byte[] permitBytes = readEntry(zip, "permits.csv", CsvImporter.MAX_CSV_BYTES);
            byte[] impactBytes = readEntry(zip, "impacts.csv", CsvImporter.MAX_CSV_BYTES);
            Properties metadata = new Properties() {
                @Override
                public synchronized Object put(Object key, Object value) {
                    if (containsKey(key)) {
                        throw new IllegalArgumentException("Duplicate metadata key: " + key);
                    }
                    return super.put(key, value);
                }
            };
            metadata.load(new ByteArrayInputStream(readEntry(zip, "metadata.properties", MAX_METADATA_BYTES)));
            validateMetadata(metadata, permitBytes, impactBytes);

            ImportResult data = new CsvImporter().read(permitBytes, impactBytes);
            data.diagnostics().forEach(d -> diagnostics.add(new Diagnostic(d.severity(),
                    "baseline/" + d.source(), d.record(), d.code(), d.message())));
            if (data.valid()) {
                checkCount(metadata, "permits.count", data.permits().size());
                checkCount(metadata, "impacts.count", data.impacts().size());
            }
            return new Result(Optional.of(data), diagnostics);
        }
    }

    private static byte[] readEntry(ZipFile zip, String name, int limit) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry.getSize() > limit) {
            throw new IOException(name + " exceeds its uncompressed size limit.");
        }
        final byte[] bytes;
        try (var input = zip.getInputStream(entry)) {
            bytes = input.readNBytes(limit + 1);
        }
        if (bytes.length > limit || entry.getSize() != bytes.length) {
            throw new IOException(name + " has an invalid or excessive uncompressed size.");
        }
        CRC32 crc = new CRC32();
        crc.update(bytes);
        if (crc.getValue() != entry.getCrc()) {
            throw new IOException(name + " failed the ZIP CRC check.");
        }
        return bytes;
    }

    private static void validateMetadata(Properties metadata, byte[] permits, byte[] impacts) throws IOException {
        if (!SnapshotStore.FORMAT.equals(required(metadata, "format"))) {
            throw new IOException("Unsupported baseline format; expected " + SnapshotStore.FORMAT + ".");
        }
        if (!SnapshotStore.sha256(permits).equals(required(metadata, "permits.sha256"))
                || !SnapshotStore.sha256(impacts).equals(required(metadata, "impacts.sha256"))) {
            throw new IOException("Baseline CSV SHA-256 does not match metadata.");
        }
        Instant.parse(required(metadata, "imported_at"));
        String retrieved = required(metadata, "retrieved_at");
        String provenance = required(metadata, "retrieved_at_provenance");
        if (retrieved.equals("unknown")) {
            if (!provenance.equals("unknown")) {
                throw new IOException("Unknown retrieval time must have unknown provenance.");
            }
        } else {
            Instant.parse(retrieved);
            if (!provenance.equals("user-supplied")) {
                throw new IOException("Known retrieval time must have user-supplied provenance.");
            }
        }
        required(metadata, "permits.count");
        required(metadata, "impacts.count");
        // Source URLs and timestamps are never consulted for matching or ordering observations.
    }

    private static String required(Properties metadata, String field) throws IOException {
        String value = metadata.getProperty(field);
        if (value == null || value.isBlank()) {
            throw new IOException("Missing baseline metadata: " + field);
        }
        return value;
    }

    private static void checkCount(Properties metadata, String field, int expected) throws IOException {
        if (Integer.parseInt(required(metadata, field)) != expected) {
            throw new IOException("Baseline metadata " + field + " does not match validated CSV content.");
        }
    }
}
