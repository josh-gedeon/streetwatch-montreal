package ca.streetwatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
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

class WatchlistCliTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-04T15:00:00Z"), ZoneOffset.UTC);
    @TempDir Path temporary;
    private record Output(int exit, String stdout, String stderr) { }

    @Test
    void watchlistOnlyReportShowsEffectiveTermsAndPreservesTheWatchlist() throws Exception {
        Path watchlist = watchlist(" # Synthetic example\n  Sainte-Catherine  \nrue de l'Église\n");
        byte[] before = Files.readAllBytes(watchlist);
        Output output = run("baseline", "--watchlist", watchlist.toString());
        assertEquals(0, output.exit());
        assertEquals("", output.stderr());
        assertTrue(output.stdout().contains("Street filters (OR): [\"Sainte-Catherine\", \"rue de l'Église\"]"));
        assertTrue(output.stdout().contains("Permits: 3 | impact rows: 5 | matching impacts: 4"));
        assertTrue(output.stdout().contains("Baseline only: historical changes are not evaluated."));
        assertArrayEquals(before, Files.readAllBytes(watchlist));
    }

    @Test
    void equivalentWatchlistAndExplicitStreetTermsGiveIdenticalOrdinaryReports() throws Exception {
        Path watchlist = watchlist("EGLISE\nsainte-catherine\n");
        Output fromFile = run("baseline", "--watchlist", watchlist.toString(), "--borough", "VILLE–MARIE");
        Output explicit = run("baseline", "--street", "EGLISE", "--street", "sainte-catherine", "--borough", "VILLE–MARIE");
        assertEquals(0, fromFile.exit());
        assertEquals(explicit, fromFile);
        assertTrue(explicit.stdout().contains("matching impacts: 3"));
    }

    @Test
    void combinesRepeatedCliTermsAndWatchlistTermsUsingOr() throws Exception {
        Path watchlist = watchlist("Sainte-Catherine\nrue de l'Église\n");
        Output output = run("candidate", "--watchlist", watchlist.toString(),
                "--street", "Nouvelle", "--street", "does-not-match");
        assertEquals(0, output.exit());
        assertTrue(output.stdout().contains("Street filters (OR): [\"Nouvelle\", \"does-not-match\", \"Sainte-Catherine\", \"rue de l'Église\"]"));
        assertTrue(output.stdout().contains("matching impacts: 5"));
    }

    @Test
    void inlineHashIsNotRemovedToProduceAnUnexpectedMatch() throws Exception {
        Path watchlist = watchlist("Sainte-Catherine # literal\n");
        Output output = run("baseline", "--watchlist", watchlist.toString());
        assertEquals(0, output.exit());
        assertTrue(output.stdout().contains("Sainte-Catherine # literal"));
        assertTrue(output.stdout().contains("matching impacts: 0"));
    }

    @Test
    void rejectsRepeatedWatchlistAndMissingSearchOptions() throws Exception {
        Path watchlist = watchlist("Sainte-Catherine\n");
        Output repeated = run("baseline", "--watchlist", watchlist.toString(), "--watchlist", watchlist.toString());
        assertEquals(2, repeated.exit());
        assertTrue(repeated.stderr().contains("Duplicate option: --watchlist"));
        assertEquals("", repeated.stdout());
        assertEquals(2, run("baseline").exit());
        assertEquals(2, execute(new String[]{"--watchlist", watchlist.toString()}).exit());
        assertEquals(2, run("baseline", "--watchlist").exit());
    }

    @Test
    void validatesTheEntireWatchlistBeforeImportingOrCreatingSnapshotDirectories() throws Exception {
        Path watchlist = watchlist("Sainte-Catherine\n\u0301\n");
        Path snapshot = temporary.resolve("not-created/candidate.zip");
        Output output = execute(new String[]{"--permits", temporary.resolve("missing-permits.csv").toString(),
                "--impacts", temporary.resolve("missing-impacts.csv").toString(),
                "--watchlist", watchlist.toString(), "--snapshot", snapshot.toString()});
        assertEquals(2, output.exit());
        assertEquals("", output.stdout());
        assertTrue(output.stderr().contains(watchlist.toString()));
        assertTrue(output.stderr().contains("line 2"));
        assertFalse(output.stderr().contains("READ_FAILED"));
        assertFalse(Files.exists(snapshot.getParent()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "directory", "empty", "comment-only", "invalid-utf8", "oversized", "unsearchable", "control"})
    void watchlistFailuresCannotReplaceASavedSnapshotEvenWithAValidStreetOption(String kind) throws Exception {
        Path watchlist = temporary.resolve("bad-watchlist.txt");
        switch (kind) {
            case "missing" -> { }
            case "directory" -> Files.createDirectory(watchlist);
            case "empty" -> Files.writeString(watchlist, "");
            case "comment-only" -> Files.writeString(watchlist, "# No searches\n");
            case "invalid-utf8" -> Files.write(watchlist, new byte[]{(byte) 0xff});
            case "oversized" -> Files.writeString(watchlist, "x".repeat(65537));
            case "unsearchable" -> Files.writeString(watchlist, "Sainte-Catherine\n\u0301\n");
            case "control" -> Files.writeString(watchlist, "Sainte-Catherine\nru\u0000e\n");
            default -> throw new IllegalArgumentException(kind);
        }
        Path saved = saveBaseline();
        byte[] before = Files.readAllBytes(saved);
        Output output = run("candidate", "--street", "rue", "--watchlist", watchlist.toString(), "--snapshot", saved.toString());
        assertEquals(2, output.exit());
        assertEquals("", output.stdout());
        assertTrue(output.stderr().contains("Watchlist"));
        assertArrayEquals(before, Files.readAllBytes(saved));
    }

    @Test
    void refusesSnapshotDestinationsEqualToTheWatchlist() throws Exception {
        Path watchlist = watchlist("Sainte-Catherine\n");
        byte[] before = Files.readAllBytes(watchlist);
        for (Path destination : List.of(watchlist, temporary.resolve("sub/../watchlist.txt"))) {
            Output output = run("baseline", "--watchlist", watchlist.toString(), "--snapshot", destination.toString());
            assertEquals(2, output.exit());
            assertTrue(output.stderr().contains("--snapshot must not overwrite the watchlist"));
            assertEquals("", output.stdout());
            assertArrayEquals(before, Files.readAllBytes(watchlist));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"symbolic", "hard"})
    void refusesExistingWatchlistAliasesInBothDirectionsWhenSupported(String kind) throws Exception {
        Path watchlist = watchlist("Sainte-Catherine\n");
        Path alias = temporary.resolve("watchlist-alias.txt");
        try {
            if (kind.equals("symbolic")) Files.createSymbolicLink(alias, watchlist);
            else Files.createLink(alias, watchlist);
        } catch (UnsupportedOperationException | IOException | SecurityException ex) {
            assumeTrue(false, kind + " links unavailable on this host: " + ex.getMessage());
        }
        byte[] before = Files.readAllBytes(watchlist);
        Output direct = run("baseline", "--watchlist", watchlist.toString(), "--snapshot", alias.toString());
        Output reverse = run("baseline", "--watchlist", alias.toString(), "--snapshot", watchlist.toString());
        for (Output output : List.of(direct, reverse)) {
            assertEquals(2, output.exit());
            assertTrue(output.stderr().contains("--snapshot must not overwrite the watchlist"));
            assertEquals("", output.stdout());
        }
        assertArrayEquals(before, Files.readAllBytes(watchlist));
        assertArrayEquals(before, Files.readAllBytes(alias));
        assertTrue(Files.isSameFile(watchlist, alias));
    }

    @Test
    void equivalentWatchlistAndStreetTermsGiveIdenticalComparisons() throws Exception {
        Path watchlist = watchlist("Sainte-Catherine\nrue de l'Église\n");
        Path baseline = saveBaseline();
        byte[] watchlistBefore = Files.readAllBytes(watchlist);
        byte[] baselineBefore = Files.readAllBytes(baseline);
        Output fromFile = run("candidate", "--watchlist", watchlist.toString(), "--compare", baseline.toString());
        Output explicit = run("candidate", "--street", "Sainte-Catherine", "--street", "rue de l'Église", "--compare", baseline.toString());
        assertEquals(0, fromFile.exit());
        assertEquals(explicit, fromFile);
        assertTrue(fromFile.stdout().contains("Matching permits: NEW=0 | REMOVED=0 | CHANGED=1 | UNCHANGED=1"));
        assertTrue(fromFile.stdout().contains("Matching impact observations: NEW=1 | REMOVED=1 | CHANGED=0 | UNCHANGED=3"));
        assertArrayEquals(watchlistBefore, Files.readAllBytes(watchlist));
        assertArrayEquals(baselineBefore, Files.readAllBytes(baseline));
    }

    @Test
    void comparisonCanSaveSeparatelyWhileWatchlistAndBaselineStayUnchanged() throws Exception {
        Path watchlist = watchlist("Sainte-Catherine\nrue de l'Église\n");
        Path baseline = saveBaseline();
        Path saved = temporary.resolve("candidate.zip");
        byte[] watchlistBefore = Files.readAllBytes(watchlist);
        byte[] baselineBefore = Files.readAllBytes(baseline);
        Output output = run("candidate", "--watchlist", watchlist.toString(), "--compare", baseline.toString(),
                "--snapshot", saved.toString());
        assertEquals(0, output.exit());
        assertTrue(new SnapshotLoader().load(saved).valid());
        assertArrayEquals(watchlistBefore, Files.readAllBytes(watchlist));
        assertArrayEquals(baselineBefore, Files.readAllBytes(baseline));
    }

    @Test
    void providedExampleAndCombinedStreetHaveTheDocumentedSyntheticCounts() throws Exception {
        // Maven Surefire runs from the project base directory by default.
        Path example = Path.of("examples", "watchlist.txt");
        assertEquals(List.of("Sainte-Catherine", "rue de l'Église"), new WatchlistReader().read(example));
        Path baseline = saveBaseline();
        Output report = run("baseline", "--watchlist", example.toString());
        assertEquals(0, report.exit());
        assertTrue(report.stdout().contains("matching impacts: 4"));
        Output combined = run("candidate", "--watchlist", example.toString(), "--street", "Nouvelle", "--compare", baseline.toString());
        assertEquals(0, combined.exit());
        assertTrue(combined.stdout().contains("Matching permits: NEW=1 | REMOVED=0 | CHANGED=1 | UNCHANGED=1"));
        assertTrue(combined.stdout().contains("Matching impact observations: NEW=2 | REMOVED=1 | CHANGED=0 | UNCHANGED=3"));
    }

    @Test
    void helpExplainsWatchlistAndCommandTimeOnlyBehavior() {
        Output output = execute(new String[]{"--help"});
        assertEquals(0, output.exit());
        assertTrue(output.stdout().contains("--watchlist FILE"));
        assertTrue(output.stdout().contains("all effective terms use OR"));
        assertTrue(output.stdout().contains("64 KiB"));
        assertTrue(output.stdout().contains("does not start background monitoring"));
    }

    private Path watchlist(String text) throws IOException {
        Path file = temporary.resolve("watchlist.txt");
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return file;
    }

    private Path saveBaseline() throws Exception {
        Path baseline = temporary.resolve("baseline.zip");
        new SnapshotStore().save(comparisonBaseline(), baseline, CLOCK.instant(), Optional.empty(), "SYNTHETIC TEST");
        return baseline;
    }

    private static Output run(String side, String... extra) throws Exception {
        List<String> args = new ArrayList<>(List.of("--permits", fixture("comparison-" + side + "-permits.csv").toString(),
                "--impacts", fixture("comparison-" + side + "-impacts.csv").toString(), "--label", "SYNTHETIC TEST"));
        args.addAll(List.of(extra));
        return execute(args.toArray(String[]::new));
    }

    private static Output execute(String[] args) {
        StringWriter out = new StringWriter();
        StringWriter err = new StringWriter();
        int code = Main.run(args, new PrintWriter(out, true), new PrintWriter(err, true), CLOCK);
        return new Output(code, out.toString(), err.toString());
    }
}
