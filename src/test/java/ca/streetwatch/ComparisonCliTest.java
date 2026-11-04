package ca.streetwatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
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
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ComparisonCliTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-03T16:00:00Z"), ZoneOffset.UTC);
    @TempDir Path temporary;
    private record Output(int exit, String stdout, String stderr) { }

    @Test
    void comparisonFindsChangesWithExitZeroAndKeepsBaselineBytes() throws Exception {
        Path baseline = baseline(comparisonBaseline());
        byte[] before = Files.readAllBytes(baseline);
        Output output = run("comparison-candidate-permits.csv", "comparison-candidate-impacts.csv",
                "--street", "rue", "--compare", baseline.toString());
        assertEquals(0, output.exit());
        assertEquals("", output.stderr());
        assertTrue(output.stdout().contains("local snapshot comparison"));
        assertTrue(output.stdout().contains("Matching changes found"));
        assertTrue(output.stdout().contains("Matching permits: NEW=1 | REMOVED=1 | CHANGED=1 | UNCHANGED=1"));
        assertTrue(output.stdout().contains("Matching impact observations: NEW=2 | REMOVED=2 | CHANGED=0 | UNCHANGED=3"));
        assertTrue(output.stdout().contains("not every dataset change"));
        assertTrue(output.stdout().contains("not real-world events"));
        assertTrue(output.stdout().contains("Impact data record: baseline=absent | candidate=3"));
        assertFalse(output.stdout().contains("Baseline only:"));
        assertArrayEquals(before, Files.readAllBytes(baseline));
    }

    @Test
    void noDifferencesAndNoMatchingEntriesAreExplicitSuccessfulComparisons() throws Exception {
        Path baseline = baseline(valid());
        Output unchanged = run("permits.csv", "impacts.csv", "--street", "EGLISE", "--compare", baseline.toString());
        assertEquals(0, unchanged.exit());
        assertTrue(unchanged.stdout().contains("No matching changes"));
        assertTrue(unchanged.stdout().contains("Matching impact observations: NEW=0 | REMOVED=0 | CHANGED=0 | UNCHANGED=1"));
        Output empty = run("permits.csv", "impacts.csv", "--street", "does-not-exist", "--compare", baseline.toString());
        assertEquals(0, empty.exit());
        assertTrue(empty.stdout().contains("No entries match the filters on either side."));
    }

    @Test
    void comparisonCanSaveASeparateCandidateWithoutChangingBaseline() throws Exception {
        Path baseline = baseline(comparisonBaseline());
        byte[] before = Files.readAllBytes(baseline);
        Path candidate = temporary.resolve("candidate.zip");
        Output output = run("comparison-candidate-permits.csv", "comparison-candidate-impacts.csv",
                "--street", "rue", "--compare", baseline.toString(), "--snapshot", candidate.toString());
        assertEquals(0, output.exit());
        assertTrue(output.stdout().contains("Validated candidate snapshot saved separately"));
        assertTrue(new SnapshotLoader().load(candidate).valid());
        assertArrayEquals(before, Files.readAllBytes(baseline));
    }

    @Test
    void refusesSameAndNormalizedAliasDestinationsBeforeWriting() throws Exception {
        Path baseline = baseline(valid());
        byte[] before = Files.readAllBytes(baseline);
        for (Path destination : List.of(baseline, temporary.resolve("sub/../baseline.zip"))) {
            Output output = run("permits.csv", "impacts.csv", "--street", "rue", "--compare", baseline.toString(),
                    "--snapshot", destination.toString());
            assertEquals(2, output.exit());
            assertTrue(output.stderr().contains("--snapshot and --compare must not use the same path or file"));
            assertEquals("", output.stdout());
            assertArrayEquals(before, Files.readAllBytes(baseline));
        }
    }

    @Test
    void refusesSymbolicLinkAliasOfBaselineWhenSupported() throws Exception {
        Path baseline = baseline(valid());
        byte[] before = Files.readAllBytes(baseline);
        Path alias = temporary.resolve("baseline-alias.zip");
        try {
            Files.createSymbolicLink(alias, baseline);
        } catch (UnsupportedOperationException | IOException | SecurityException ex) {
            assumeTrue(false, "Symbolic links unavailable: " + ex.getMessage());
        }
        Output output = run("permits.csv", "impacts.csv", "--street", "rue", "--compare", baseline.toString(),
                "--snapshot", alias.toString());
        assertEquals(2, output.exit());
        assertArrayEquals(before, Files.readAllBytes(baseline));
        assertTrue(Files.isSymbolicLink(alias));
    }

    @Test
    void invalidBaselineCannotReplaceAnExistingSavedCandidate() throws Exception {
        Path baseline = temporary.resolve("corrupt.zip");
        Files.writeString(baseline, "bad archive");
        byte[] baselineBefore = Files.readAllBytes(baseline);
        Path savedCandidate = baseline(valid());
        byte[] previous = Files.readAllBytes(savedCandidate);
        Output output = run("permits.csv", "impacts.csv", "--street", "rue", "--compare", baseline.toString(),
                "--snapshot", savedCandidate.toString());
        assertEquals(3, output.exit());
        assertEquals("", output.stdout());
        assertTrue(output.stderr().contains("INVALID_BASELINE"));
        assertTrue(output.stderr().contains("Baseline rejected"));
        assertArrayEquals(baselineBefore, Files.readAllBytes(baseline));
        assertArrayEquals(previous, Files.readAllBytes(savedCandidate));
    }

    @Test
    void missingBaselineIsAnErrorNotNoChanges() throws Exception {
        Path output = temporary.resolve("new.zip");
        Output result = run("permits.csv", "impacts.csv", "--street", "rue", "--compare",
                temporary.resolve("missing.zip").toString(), "--snapshot", output.toString());
        assertEquals(3, result.exit());
        assertEquals("", result.stdout());
        assertFalse(Files.exists(output));
    }

    @Test
    void incompatibleBaselineIsRejectedWithoutReportingOrSavingChanges() throws Exception {
        Path baseline = fixture("baseline-incompatible-synthetic.zip");
        byte[] before = Files.readAllBytes(baseline);
        Path savedCandidate = temporary.resolve("new.zip");
        Output result = run("permits.csv", "impacts.csv", "--street", "rue", "--compare", baseline.toString(),
                "--snapshot", savedCandidate.toString());
        assertEquals(3, result.exit());
        assertEquals("", result.stdout());
        assertTrue(result.stderr().contains("Unsupported baseline format"));
        assertFalse(Files.exists(savedCandidate));
        assertArrayEquals(before, Files.readAllBytes(baseline));
    }

    @Test
    void invalidCandidatePreservesBothBaselineAndSavedDestination() throws Exception {
        Path baseline = baseline(valid());
        Path savedCandidate = temporary.resolve("previous-candidate.zip");
        Files.copy(baseline, savedCandidate);
        byte[] before = Files.readAllBytes(baseline);
        Output output = run("permits.csv", "impacts-unmatched.csv", "--street", "rue", "--compare", baseline.toString(),
                "--snapshot", savedCandidate.toString());
        assertEquals(3, output.exit());
        assertEquals("", output.stdout());
        assertTrue(output.stderr().contains("UNMATCHED_REFERENCE"));
        assertArrayEquals(before, Files.readAllBytes(baseline));
        assertArrayEquals(before, Files.readAllBytes(savedCandidate));
    }

    @Test
    void saveFailureRetainsExitFourAndBaselineBytes() throws Exception {
        Path baseline = baseline(valid());
        byte[] before = Files.readAllBytes(baseline);
        Path directory = Files.createDirectory(temporary.resolve("not-a-zip"));
        Files.writeString(directory.resolve("keep.txt"), "previous content");
        Output result = run("permits.csv", "impacts.csv", "--street", "rue", "--compare", baseline.toString(),
                "--snapshot", directory.toString());
        assertEquals(4, result.exit());
        assertEquals("", result.stdout());
        assertTrue(result.stderr().contains("Snapshot save failed"));
        assertEquals("previous content", Files.readString(directory.resolve("keep.txt")));
        assertArrayEquals(before, Files.readAllBytes(baseline));
    }

    @Test
    void compareDoesNotRelaxRequiredArgumentsAndAppearsInHelp() throws Exception {
        Path baseline = baseline(valid());
        assertEquals(2, execute(new String[]{"--compare", baseline.toString()}).exit());
        assertEquals(2, run("permits.csv", "impacts.csv", "--compare", baseline.toString()).exit());
        Output repeated = run("permits.csv", "impacts.csv", "--street", "rue", "--compare", baseline.toString(), "--compare", baseline.toString());
        assertEquals(2, repeated.exit());
        assertTrue(repeated.stderr().contains("Duplicate option"));
        assertTrue(execute(new String[]{"--help"}).stdout().contains("--compare FILE.zip"));
    }

    private Path baseline(ImportResult data) throws Exception {
        Path target = temporary.resolve("baseline.zip");
        new SnapshotStore().save(data, target, CLOCK.instant(), Optional.empty(), "SYNTHETIC TEST");
        return target;
    }

    private static Output run(String permits, String impacts, String... extra) throws Exception {
        List<String> arguments = new ArrayList<>(List.of("--permits", fixture(permits).toString(),
                "--impacts", fixture(impacts).toString()));
        arguments.addAll(List.of(extra));
        return execute(arguments.toArray(String[]::new));
    }

    private static Output execute(String[] args) {
        StringWriter out = new StringWriter();
        StringWriter err = new StringWriter();
        int code = Main.run(args, new PrintWriter(out, true), new PrintWriter(err, true), CLOCK);
        return new Output(code, out.toString(), err.toString());
    }
}
