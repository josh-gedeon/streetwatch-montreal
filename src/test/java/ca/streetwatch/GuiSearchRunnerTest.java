package ca.streetwatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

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
import java.util.Set;
import java.util.stream.Collectors;

import static ca.streetwatch.TestFixtures.fixture;
import static org.junit.jupiter.api.Assertions.*;

class GuiSearchRunnerTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-02T15:00:00Z"), ZoneOffset.UTC);
    private final GuiSearchRunner runner = new GuiSearchRunner(CLOCK);
    @TempDir Path temporary;

    @Test
    void pathsContainingSpacesProduceTheSameReportAsTheCli() throws Exception {
        Path directory = Files.createDirectory(temporary.resolve("selected data"));
        Path permits = Files.copy(fixture("permits.csv"), directory.resolve("permit observations.csv"));
        Path impacts = Files.copy(fixture("impacts.csv"), directory.resolve("street impacts.csv"));

        GuiSearchRunner.Result result = runner.search(permits, impacts, List.of("EGLISE"),
                Optional.of("ville-marie"), Optional.empty());

        assertEquals(0, result.exitCode());
        assertEquals("", result.diagnostics());
        assertTrue(result.report().contains("Permits: 2 | impact rows: 4 | matching impacts: 1"));
        assertTrue(result.report().contains("rue de l'Église | Ville-Marie"));
        assertTrue(result.report().contains("Retrieved at: unknown"));
        assertTrue(result.report().contains("Baseline only: historical changes are not evaluated."));
        assertMatchesCli(result, permits, impacts, "--street", "EGLISE", "--borough", "ville-marie");
    }

    @Test
    void multipleStreetTermsUseOrAndKeepExistingBoroughNormalization() throws Exception {
        Path permits = fixture("permits.csv");
        Path impacts = fixture("impacts.csv");
        List<String> streets = List.of("eglise", "sainte-catherine");

        GuiSearchRunner.Result result = runner.search(permits, impacts, streets,
                Optional.of("VILLE–MARIE"), Optional.empty());

        assertEquals(0, result.exitCode());
        assertTrue(result.report().contains("matching impacts: 3"));
        assertTrue(result.report().contains("Street filters (OR): [\"eglise\", \"sainte-catherine\"]"));
        assertMatchesCli(result, permits, impacts, "--street", "eglise", "--street", "sainte-catherine",
                "--borough", "VILLE–MARIE");
    }

    @Test
    void noMatchesIsSuccessfulAndBoroughMatchingRemainsExact() throws Exception {
        Path permits = fixture("permits.csv");
        Path impacts = fixture("impacts.csv");

        GuiSearchRunner.Result result = runner.search(permits, impacts, List.of("rue"),
                Optional.of("Ville"), Optional.empty());

        assertEquals(0, result.exitCode());
        assertEquals("", result.diagnostics());
        assertTrue(result.report().contains("matching impacts: 0"));
        assertTrue(result.report().contains("No matching announced impacts in this imported snapshot."));
        assertMatchesCli(result, permits, impacts, "--street", "rue", "--borough", "Ville");
    }

    @Test
    void watchlistOnlySearchSupportsAPathWithSpaces() throws Exception {
        Path permits = fixture("permits.csv");
        Path impacts = fixture("impacts.csv");
        Path watchlist = temporary.resolve("my street list.txt");
        Files.writeString(watchlist, "# Local searches\n\nrue de l'Église\n");

        GuiSearchRunner.Result result = runner.search(permits, impacts, List.of(),
                Optional.empty(), Optional.of(watchlist));

        assertEquals(0, result.exitCode());
        assertEquals("", result.diagnostics());
        assertTrue(result.report().contains("matching impacts: 1"));
        assertMatchesCli(result, permits, impacts, "--watchlist", watchlist.toString());
    }

    @Test
    void explicitAndWatchlistTermsRetainOrderDuplicatesAndOrMatching() throws Exception {
        Path permits = fixture("permits.csv");
        Path impacts = fixture("impacts.csv");
        Path watchlist = temporary.resolve("watchlist.txt");
        Files.writeString(watchlist, "Sainte-Catherine\neglise\n");

        GuiSearchRunner.Result result = runner.search(permits, impacts, List.of("eglise"),
                Optional.empty(), Optional.of(watchlist));

        assertEquals(0, result.exitCode());
        assertTrue(result.report().contains("matching impacts: 4"));
        assertTrue(result.report().contains("Street filters (OR): [\"eglise\", \"Sainte-Catherine\", \"eglise\"]"));
        assertMatchesCli(result, permits, impacts, "--street", "eglise", "--watchlist", watchlist.toString());
    }

    @Test
    void invalidWatchlistIsRejectedBeforeCsvImportEvenWithAValidStreet() throws Exception {
        Path permits = temporary.resolve("missing permits.csv");
        Path impacts = temporary.resolve("missing impacts.csv");
        Path watchlist = temporary.resolve("invalid watchlist.txt");
        Files.writeString(watchlist, "eglise\n\u0301\n");

        GuiSearchRunner.Result result = runner.search(permits, impacts, List.of("rue"),
                Optional.empty(), Optional.of(watchlist));

        assertEquals(2, result.exitCode());
        assertEquals("", result.report());
        assertTrue(result.diagnostics().contains("line 2"));
        assertFalse(result.diagnostics().contains("READ_FAILED"));
        assertMatchesCli(result, permits, impacts, "--street", "rue", "--watchlist", watchlist.toString());
    }

    @Test
    void missingCsvReturnsTheExistingReadFailure() throws Exception {
        Path permits = fixture("permits.csv");
        Path impacts = temporary.resolve("missing impacts.csv");

        GuiSearchRunner.Result result = runner.search(permits, impacts, List.of("rue"),
                Optional.empty(), Optional.empty());

        assertEquals(3, result.exitCode());
        assertEquals("", result.report());
        assertTrue(result.diagnostics().contains("READ_FAILED"));
        assertMatchesCli(result, permits, impacts, "--street", "rue");
    }

    @ParameterizedTest
    @CsvSource({
            "permits.csv, impacts-unmatched.csv, UNMATCHED_REFERENCE",
            "permits.csv, impacts-malformed.csv, MALFORMED_CSV",
            "permits.csv, impacts-invalid-utf8.csv, INVALID_UTF8",
            "permits-invalid.csv, impacts.csv, INVALID_DATE"
    })
    void rejectedCsvPreservesCliDiagnosticsWithoutAPartialReport(String permitFile, String impactFile,
                                                               String diagnosticCode) throws Exception {
        Path permits = fixture(permitFile);
        Path impacts = fixture(impactFile);

        GuiSearchRunner.Result result = runner.search(permits, impacts, List.of("rue"),
                Optional.empty(), Optional.empty());

        assertEquals(3, result.exitCode());
        assertEquals("", result.report());
        assertTrue(result.diagnostics().contains(diagnosticCode));
        assertMatchesCli(result, permits, impacts, "--street", "rue");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\u0301", "--snapshot"})
    void invalidStreetTermsAreNotSilentlyRemovedOrReinterpreted(String street) throws Exception {
        Path permits = fixture("permits.csv");
        Path impacts = fixture("impacts.csv");

        GuiSearchRunner.Result result = runner.search(permits, impacts, List.of(street),
                Optional.empty(), Optional.empty());

        assertEquals(2, result.exitCode());
        assertEquals("", result.report());
        assertTrue(result.diagnostics().contains("Invalid command:"));
        assertMatchesCli(result, permits, impacts, "--street", street);
    }

    @Test
    void missingStreetAndWatchlistReturnsTheExistingCommandError() throws Exception {
        Path permits = fixture("permits.csv");
        Path impacts = fixture("impacts.csv");

        GuiSearchRunner.Result result = runner.search(permits, impacts, List.of(),
                Optional.empty(), Optional.empty());

        assertEquals(2, result.exitCode());
        assertEquals("", result.report());
        assertMatchesCli(result, permits, impacts);
    }

    @Test
    void suppliedBlankBoroughIsNotTreatedAsAnAbsentBorough() throws Exception {
        Path permits = fixture("permits.csv");
        Path impacts = fixture("impacts.csv");

        GuiSearchRunner.Result result = runner.search(permits, impacts, List.of("rue"),
                Optional.of(" "), Optional.empty());

        assertEquals(2, result.exitCode());
        assertEquals("", result.report());
        assertMatchesCli(result, permits, impacts, "--street", "rue", "--borough", " ");
    }

    @Test
    void warningsRemainSeparateFromASuccessfulReport() throws Exception {
        Path permits = fixture("permits-duplicate.csv");
        Path impacts = fixture("impacts-duplicate.csv");

        GuiSearchRunner.Result result = runner.search(permits, impacts, List.of("rue"),
                Optional.empty(), Optional.empty());

        assertEquals(0, result.exitCode());
        assertTrue(result.report().contains("Permits: 2 | impact rows: 5"));
        assertTrue(result.diagnostics().contains("WARNING DUPLICATE_PERMIT"));
        assertTrue(result.diagnostics().contains("WARNING DUPLICATE_IMPACT"));
        assertFalse(result.report().contains("WARNING"));
        assertMatchesCli(result, permits, impacts, "--street", "rue");
    }

    @Test
    void optionLikeTextCannotEnableSavingAndInputsRemainUnchanged() throws Exception {
        Path permits = Files.copy(fixture("permits.csv"), temporary.resolve("permits.csv"));
        Path impacts = Files.copy(fixture("impacts.csv"), temporary.resolve("impacts.csv"));
        Path baseline = Files.copy(fixture("baseline-v1-synthetic.zip"), temporary.resolve("baseline.zip"));
        Path watchlist = temporary.resolve("watchlist.txt");
        Files.writeString(watchlist, "eglise\n");
        byte[] permitsBefore = Files.readAllBytes(permits);
        byte[] impactsBefore = Files.readAllBytes(impacts);
        byte[] baselineBefore = Files.readAllBytes(baseline);
        byte[] watchlistBefore = Files.readAllBytes(watchlist);
        Set<Path> filesBefore = filesInTemporaryDirectory();
        String literalStreet = "eglise --snapshot " + baseline;

        GuiSearchRunner.Result result = runner.search(permits, impacts, List.of(literalStreet),
                Optional.empty(), Optional.of(watchlist));

        assertEquals(0, result.exitCode());
        assertTrue(result.report().contains("matching impacts: 1"));
        assertMatchesCli(result, permits, impacts, "--street", literalStreet, "--watchlist", watchlist.toString());
        assertEquals(filesBefore, filesInTemporaryDirectory());
        assertArrayEquals(permitsBefore, Files.readAllBytes(permits));
        assertArrayEquals(impactsBefore, Files.readAllBytes(impacts));
        assertArrayEquals(baselineBefore, Files.readAllBytes(baseline));
        assertArrayEquals(watchlistBefore, Files.readAllBytes(watchlist));
    }

    @Test
    void separateSearchesDoNotRetainEarlierReportsOrDiagnostics() throws Exception {
        Path permits = fixture("permits.csv");
        Path impacts = fixture("impacts.csv");
        GuiSearchRunner.Result first = runner.search(permits, impacts, List.of(), Optional.empty(), Optional.empty());
        GuiSearchRunner.Result second = runner.search(permits, impacts, List.of("eglise"), Optional.empty(), Optional.empty());
        GuiSearchRunner.Result third = runner.search(permits, impacts, List.of("unmatched street"), Optional.empty(), Optional.empty());

        assertEquals(2, first.exitCode());
        assertEquals(0, second.exitCode());
        assertEquals("", second.diagnostics());
        assertTrue(second.report().contains("matching impacts: 1"));
        assertEquals(0, third.exitCode());
        assertTrue(third.report().contains("matching impacts: 0"));
        assertMatchesCli(third, permits, impacts, "--street", "unmatched street");
    }

    @Test
    void defaultRunnerCanSearchWithoutSwingOrAVisibleDesktop() throws Exception {
        GuiSearchRunner.Result result = new GuiSearchRunner().search(fixture("permits.csv"), fixture("impacts.csv"),
                List.of("eglise"), Optional.empty(), Optional.empty());

        assertEquals(0, result.exitCode());
        assertEquals("", result.diagnostics());
        assertTrue(result.report().contains("matching impacts: 1"));
    }

    private Set<Path> filesInTemporaryDirectory() throws Exception {
        try (var paths = Files.list(temporary)) {
            return paths.collect(Collectors.toSet());
        }
    }

    private static void assertMatchesCli(GuiSearchRunner.Result actual, Path permits, Path impacts,
                                         String... searchArguments) {
        List<String> arguments = new ArrayList<>(List.of("--permits", permits.toString(), "--impacts", impacts.toString()));
        arguments.addAll(List.of(searchArguments));
        StringWriter out = new StringWriter();
        StringWriter err = new StringWriter();
        int code = Main.run(arguments.toArray(String[]::new), new PrintWriter(out, true), new PrintWriter(err, true), CLOCK);
        assertEquals(new GuiSearchRunner.Result(code, out.toString(), err.toString()), actual);
    }
}
