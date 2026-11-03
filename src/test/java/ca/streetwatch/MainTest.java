package ca.streetwatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static ca.streetwatch.TestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class MainTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-02T15:00:00Z"), ZoneOffset.UTC);
    @TempDir Path temporary;

    private record Output(int exit, String stdout, String stderr) { }

    @Test
    void filtersAccentsAndBoroughAndReportsOnlyABaseline() throws Exception {
        Output output = execute(arguments("--street", "EGLISE", "--borough", "ville-marie", "--label", "SYNTHETIC DEMO"));
        assertEquals(0, output.exit());
        assertEquals("", output.stderr());
        assertTrue(output.stdout().contains("Permits: 2 | impact rows: 4 | matching impacts: 1"));
        assertTrue(output.stdout().contains("rue de l'Église | Ville-Marie"));
        assertTrue(output.stdout().contains("Segment: not supplied -> not supplied"));
        assertTrue(output.stdout().contains("2026-11-02T09:00:00-05:00"));
        assertTrue(output.stdout().contains("Retrieved at: unknown"));
        assertTrue(output.stdout().contains("Baseline only: historical changes are not evaluated."));
        assertFalse(output.stdout().contains("[id=0002]"));
    }

    @Test
    void repeatedStreetFiltersUseOrAndBoroughUsesAnExactNormalizedName() throws Exception {
        Output output = execute(arguments("--street", "eglise", "--street", "sainte-catherine", "--borough", "VILLE–MARIE"));
        assertEquals(0, output.exit());
        assertTrue(output.stdout().contains("matching impacts: 3"));
        Output partialBorough = execute(arguments("--street", "rue", "--borough", "Ville"));
        assertEquals(0, partialBorough.exit());
        assertTrue(partialBorough.stdout().contains("matching impacts: 0"));
    }

    @Test
    void intersectionNamesDoNotCountAsTheAffectedStreet() throws Exception {
        Output output = execute(arguments("--street", "Saint-Denis"));
        assertEquals(0, output.exit());
        assertTrue(output.stdout().contains("No matching announced impacts in this imported snapshot."));
    }

    @Test
    void failedImportDoesNotTouchPreviousSavedData() throws Exception {
        Path target = temporary.resolve("baseline.zip");
        new SnapshotStore().save(valid(), target, CLOCK.instant(), Optional.empty(), "SYNTHETIC TEST");
        byte[] before = Files.readAllBytes(target);
        Output output = execute(new String[]{"--permits", fixture("permits.csv").toString(),
                "--impacts", fixture("impacts-unmatched.csv").toString(),
                "--street", "rue", "--snapshot", target.toString()});
        assertEquals(3, output.exit());
        assertEquals("", output.stdout());
        assertTrue(output.stderr().contains("UNMATCHED_REFERENCE"));
        assertTrue(output.stderr().contains("Existing saved data is unchanged."));
        assertArrayEquals(before, Files.readAllBytes(target));
    }

    @Test
    void savingFirstImportExplicitlyEstablishesABaseline() throws Exception {
        Path target = temporary.resolve("baseline.zip");
        Output output = execute(arguments("--street", "eglise", "--snapshot", target.toString(), "--label", "SYNTHETIC TEST"));
        assertEquals(0, output.exit());
        assertTrue(Files.exists(target));
        assertTrue(output.stdout().contains("Validated baseline snapshot saved. Historical changes were not evaluated."));
    }

    @Test
    void snapshotCannotOverwriteAnInputCsv() throws Exception {
        Path permits = temporary.resolve("permits.csv");
        Files.copy(fixture("permits.csv"), permits);
        byte[] before = Files.readAllBytes(permits);
        Output output = execute(new String[]{"--permits", permits.toString(),
                "--impacts", fixture("impacts.csv").toString(), "--street", "rue", "--snapshot", permits.toString()});
        assertEquals(2, output.exit());
        assertTrue(output.stderr().contains("must not overwrite either input CSV"));
        assertArrayEquals(before, Files.readAllBytes(permits));
    }

    @Test
    void invalidRetrievalTimestampIsACommandErrorAndCannotSave() throws Exception {
        Path target = temporary.resolve("baseline.zip");
        Output output = execute(arguments("--street", "rue", "--snapshot", target.toString(), "--retrieved-at", "yesterday"));
        assertEquals(2, output.exit());
        assertTrue(output.stderr().contains("Invalid command"));
        assertFalse(Files.exists(target));
    }

    @Test
    void unknownDuplicateAndMissingOptionsAreRejected() throws Exception {
        Output unknown = execute(arguments("--street", "rue", "--unknown", "value"));
        assertEquals(2, unknown.exit());
        assertTrue(unknown.stderr().contains("Unknown option"));
        Output duplicate = execute(arguments("--street", "rue", "--borough", "Verdun", "--borough", "Ville-Marie"));
        assertEquals(2, duplicate.exit());
        assertTrue(duplicate.stderr().contains("Duplicate option"));
        Output missing = execute(new String[]{"--permits"});
        assertEquals(2, missing.exit());
        assertTrue(missing.stderr().contains("Missing or blank value"));
    }

    @Test
    void helpNeedsNoFiles() {
        Output output = execute(new String[]{"--help"});
        assertEquals(0, output.exit());
        assertTrue(output.stdout().contains("Usage:"));
        assertEquals("", output.stderr());
    }

    private static String[] arguments(String... extras) throws Exception {
        List<String> args = new ArrayList<>(List.of("--permits", fixture("permits.csv").toString(),
                "--impacts", fixture("impacts.csv").toString()));
        args.addAll(List.of(extras));
        return args.toArray(String[]::new);
    }

    private static Output execute(String[] args) {
        StringWriter stdout = new StringWriter();
        StringWriter stderr = new StringWriter();
        int status = Main.run(args, new PrintWriter(stdout, true), new PrintWriter(stderr, true), CLOCK);
        return new Output(status, stdout.toString(), stderr.toString());
    }
}
