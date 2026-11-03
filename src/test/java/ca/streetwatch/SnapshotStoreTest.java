package ca.streetwatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;
import java.util.Properties;
import java.util.zip.ZipFile;

import static ca.streetwatch.TestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class SnapshotStoreTest {
    private static final Instant IMPORTED = Instant.parse("2026-11-02T15:00:00Z");
    @TempDir Path temporary;

    @Test
    void savesOriginalBytesAndSeparateTimestampMetadata() throws Exception {
        Path target = temporary.resolve("baseline.zip");
        Instant retrieved = Instant.parse("2026-11-02T14:30:00Z");
        new SnapshotStore().save(valid(), target, IMPORTED, Optional.of(retrieved), "SYNTHETIC TEST");
        try (ZipFile zip = new ZipFile(target.toFile())) {
            assertEquals(3, zip.size());
            assertArrayEquals(Files.readAllBytes(fixture("permits.csv")), bytes(zip, "permits.csv"));
            assertArrayEquals(Files.readAllBytes(fixture("impacts.csv")), bytes(zip, "impacts.csv"));
            Properties metadata = metadata(zip);
            assertEquals(IMPORTED.toString(), metadata.getProperty("imported_at"));
            assertEquals(retrieved.toString(), metadata.getProperty("retrieved_at"));
            assertEquals("user-supplied", metadata.getProperty("retrieved_at_provenance"));
            assertEquals("not_evaluated", metadata.getProperty("historical_changes"));
            assertEquals("SYNTHETIC TEST", metadata.getProperty("input_label"));
            assertEquals("4", metadata.getProperty("impacts.count"));
        }
    }

    @Test
    void invalidImportLeavesPreviousSnapshotUnchanged() throws Exception {
        Path target = temporary.resolve("baseline.zip");
        SnapshotStore store = new SnapshotStore();
        store.save(valid(), target, IMPORTED, Optional.empty(), "SYNTHETIC TEST");
        byte[] before = Files.readAllBytes(target);
        ImportResult invalid = read("permits.csv", "impacts-unmatched.csv");
        assertThrows(IllegalArgumentException.class,
                () -> store.save(invalid, target, IMPORTED, Optional.empty(), "SYNTHETIC TEST"));
        assertArrayEquals(before, Files.readAllBytes(target));
    }

    @Test
    void promotionFailureLeavesPreviousSnapshotUnchangedAndCleansCandidate() throws Exception {
        Path target = temporary.resolve("baseline.zip");
        new SnapshotStore().save(valid(), target, IMPORTED, Optional.empty(), "SYNTHETIC TEST");
        byte[] before = Files.readAllBytes(target);
        SnapshotStore failing = new SnapshotStore((candidate, destination) -> {
            assertTrue(Files.exists(candidate));
            throw new IOException("Simulated atomic promotion failure");
        });
        ImportResult accepted = valid();
        IOException failure = assertThrows(IOException.class,
                () -> failing.save(accepted, target, IMPORTED, Optional.empty(), "SYNTHETIC TEST"));
        assertEquals("Simulated atomic promotion failure", failure.getMessage());
        assertArrayEquals(before, Files.readAllBytes(target));
        try (var entries = Files.list(temporary)) {
            assertEquals(0, entries.filter(p -> p.getFileName().toString().startsWith(".streetwatch-")).count());
        }
    }

    @Test
    void rejectedFirstImportDoesNotCreateDestinationDirectories() throws Exception {
        Path target = temporary.resolve("not-created/baseline.zip");
        ImportResult invalid = read("permits-conflict.csv", "impacts.csv");
        assertThrows(IllegalArgumentException.class,
                () -> new SnapshotStore().save(invalid, target, IMPORTED, Optional.empty(), "SYNTHETIC TEST"));
        assertFalse(Files.exists(target.getParent()));
    }

    @Test
    void sourceMutationAfterValidationCannotChangeSavedBytes() throws Exception {
        Path permits = temporary.resolve("permits.csv");
        Files.copy(fixture("permits.csv"), permits);
        ImportResult accepted = new CsvImporter().read(permits, fixture("impacts.csv"));
        assertTrue(accepted.valid());
        Files.writeString(permits, "broken after validation");
        // Even a caller modifying an accessor result cannot modify the retained candidate.
        accepted.permitsCsv()[0] = '!';
        Path target = temporary.resolve("baseline.zip");
        new SnapshotStore().save(accepted, target, IMPORTED, Optional.empty(), "SYNTHETIC TEST");
        try (ZipFile zip = new ZipFile(target.toFile())) {
            assertArrayEquals(Files.readAllBytes(fixture("permits.csv")), bytes(zip, "permits.csv"));
        }
    }

    @Test
    void unknownRetrievalTimeIsNotGuessedFromLoadDateOrFileModificationTime() throws Exception {
        Path target = temporary.resolve("baseline.zip");
        new SnapshotStore().save(valid(), target, IMPORTED, Optional.empty(), "SYNTHETIC TEST");
        try (ZipFile zip = new ZipFile(target.toFile())) {
            assertEquals("unknown", metadata(zip).getProperty("retrieved_at"));
            assertEquals(IMPORTED.toString(), metadata(zip).getProperty("imported_at"));
            assertTrue(new String(bytes(zip, "permits.csv"), java.nio.charset.StandardCharsets.UTF_8)
                    .contains("2026-11-01T00:00:00Z"));
        }
    }

    private static byte[] bytes(ZipFile zip, String name) throws IOException {
        try (var input = zip.getInputStream(zip.getEntry(name))) {
            return input.readAllBytes();
        }
    }

    private static Properties metadata(ZipFile zip) throws IOException {
        Properties properties = new Properties();
        try (var input = zip.getInputStream(zip.getEntry("metadata.properties"))) {
            properties.load(input);
        }
        return properties;
    }
}
