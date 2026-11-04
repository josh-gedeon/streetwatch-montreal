package ca.streetwatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import static ca.streetwatch.TestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class SnapshotLoaderTest {
    @TempDir Path temporary;

    @Test
    void loadsFrozenSyntheticV1FormatAndPreservesBytes() throws Exception {
        Path file = fixture("baseline-v1-synthetic.zip");
        byte[] original = Files.readAllBytes(file);
        SnapshotLoader.Result result = new SnapshotLoader().load(file);
        assertTrue(result.valid());
        assertEquals(List.of(), result.diagnostics());
        assertEquals(2, result.data().orElseThrow().permits().size());
        assertEquals(4, result.data().orElseThrow().joinedImpacts().size());
        assertArrayEquals(Files.readAllBytes(fixture("permits.csv")), result.data().orElseThrow().permitsCsv());
        assertArrayEquals(original, Files.readAllBytes(file));
    }

    @Test
    void loadsWriterOutputAndKeepsDuplicatePolicyDiagnostics() throws Exception {
        Path file = temporary.resolve("baseline.zip");
        new SnapshotStore().save(read("permits-duplicate.csv", "impacts-duplicate.csv"), file,
                Instant.parse("2026-11-03T16:00:00Z"), Optional.empty(), "SYNTHETIC TEST");
        SnapshotLoader.Result result = new SnapshotLoader().load(file);
        assertTrue(result.valid());
        assertEquals(2, result.data().orElseThrow().permits().size());
        assertEquals(5, result.data().orElseThrow().impacts().size());
        assertEquals(List.of("DUPLICATE_PERMIT", "DUPLICATE_IMPACT"), result.diagnostics().stream().map(Diagnostic::code).toList());
        assertEquals("baseline/impacts", result.diagnostics().get(1).source());
    }

    @ParameterizedTest
    @CsvSource({"format,streetwatch-baseline-v999", "permits.sha256,bad-hash", "impacts.count,99",
            "permits.count,not-an-integer", "imported_at,yesterday", "retrieved_at,yesterday",
            "retrieved_at_provenance,user-supplied"})
    void rejectsIncompatibleOrInconsistentMetadata(String field, String value) throws Exception {
        Map<String, byte[]> entries = entries();
        Properties metadata = metadata(entries);
        metadata.setProperty(field, value);
        putMetadata(entries, metadata);
        SnapshotLoader.Result result = new SnapshotLoader().load(write(entries));
        assertFalse(result.valid());
        assertEquals("INVALID_BASELINE", result.diagnostics().get(0).code());
        assertEquals("baseline", result.diagnostics().get(0).source());
    }

    @Test
    void rejectsMissingMetadataFieldsAndDuplicateMetadataKeys() throws Exception {
        Map<String, byte[]> entries = entries();
        Properties metadata = metadata(entries);
        metadata.remove("format");
        putMetadata(entries, metadata);
        var missing = new SnapshotLoader().load(write(entries));
        assertFalse(missing.valid());
        assertTrue(missing.diagnostics().get(0).message().contains("Missing baseline metadata: format"));
        entries = entries();
        String repeated = new String(entries.get("metadata.properties"), StandardCharsets.ISO_8859_1)
                + "format=streetwatch-baseline-v1\n";
        entries.put("metadata.properties", repeated.getBytes(StandardCharsets.ISO_8859_1));
        var duplicate = new SnapshotLoader().load(write(entries));
        assertFalse(duplicate.valid());
        assertTrue(duplicate.diagnostics().get(0).message().contains("Duplicate metadata key"));
    }

    @Test
    void rejectsMissingAndCorruptArchives() throws Exception {
        assertFalse(new SnapshotLoader().load(temporary.resolve("missing.zip")).valid());
        Path corrupt = temporary.resolve("broken.zip");
        Files.writeString(corrupt, "This is not a ZIP archive.");
        var result = new SnapshotLoader().load(corrupt);
        assertFalse(result.valid());
        assertEquals("INVALID_BASELINE", result.diagnostics().get(0).code());
    }

    @Test
    void rejectsMissingUnexpectedAndOversizedEntries() throws Exception {
        Map<String, byte[]> entries = entries();
        entries.remove("impacts.csv");
        assertFalse(new SnapshotLoader().load(write(entries)).valid());
        entries = entries();
        entries.put("../unexpected.txt", new byte[]{1});
        var extra = new SnapshotLoader().load(write(entries));
        assertFalse(extra.valid());
        assertTrue(extra.diagnostics().get(0).message().contains("Unexpected or duplicate archive entry"));
        entries = entries();
        entries.put("metadata.properties", new byte[64 * 1024 + 1]);
        var oversized = new SnapshotLoader().load(write(entries));
        assertFalse(oversized.valid());
        assertTrue(oversized.diagnostics().get(0).message().contains("size limit"));
    }

    @Test
    void validHashesCannotBypassCsvValidationOrJoining() throws Exception {
        Map<String, byte[]> entries = entries();
        byte[] unmatched = Files.readAllBytes(fixture("impacts-unmatched.csv"));
        entries.put("impacts.csv", unmatched);
        Properties metadata = metadata(entries);
        metadata.setProperty("impacts.sha256", SnapshotStore.sha256(unmatched));
        metadata.setProperty("impacts.count", "5");
        putMetadata(entries, metadata);
        var result = new SnapshotLoader().load(write(entries));
        assertFalse(result.valid());
        assertEquals(List.of("UNMATCHED_REFERENCE"), result.diagnostics().stream().map(Diagnostic::code).toList());
        assertEquals("baseline/impacts", result.diagnostics().get(0).source());
        assertEquals(5, result.diagnostics().get(0).record());
    }

    @ParameterizedTest
    @CsvSource({"permits,permits-invalid.csv,INVALID_DATE", "permits,permits-missing-header.csv,MISSING_HEADERS",
            "impacts,impacts-malformed.csv,MALFORMED_CSV", "impacts,impacts-invalid-utf8.csv,INVALID_UTF8"})
    void baselineCsvUsesTheSameValidationAsLocalImports(String resource, String input, String code) throws Exception {
        Map<String, byte[]> entries = entries();
        byte[] bytes = Files.readAllBytes(fixture(input));
        entries.put(resource + ".csv", bytes);
        Properties metadata = metadata(entries);
        metadata.setProperty(resource + ".sha256", SnapshotStore.sha256(bytes));
        putMetadata(entries, metadata);
        var result = new SnapshotLoader().load(write(entries));
        assertFalse(result.valid());
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.code().equals(code)
                && d.source().equals("baseline/" + resource)));
    }

    private static Map<String, byte[]> entries() throws Exception {
        Map<String, byte[]> result = new LinkedHashMap<>();
        try (ZipFile zip = new ZipFile(fixture("baseline-v1-synthetic.zip").toFile())) {
            for (String name : List.of("permits.csv", "impacts.csv", "metadata.properties")) {
                try (var input = zip.getInputStream(zip.getEntry(name))) {
                    result.put(name, input.readAllBytes());
                }
            }
        }
        return result;
    }

    private static Properties metadata(Map<String, byte[]> entries) throws Exception {
        Properties properties = new Properties();
        properties.load(new ByteArrayInputStream(entries.get("metadata.properties")));
        return properties;
    }

    private static void putMetadata(Map<String, byte[]> entries, Properties metadata) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        metadata.store(bytes, "SYNTHETIC TEST");
        entries.put("metadata.properties", bytes.toByteArray());
    }

    private Path write(Map<String, byte[]> entries) throws Exception {
        Path file = temporary.resolve("candidate-baseline.zip");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
            for (var entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return file;
    }

}
