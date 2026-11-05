package ca.streetwatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;
import java.awt.Component;
import java.awt.Container;
import java.beans.PropertyChangeListener;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static ca.streetwatch.TestFixtures.fixture;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises Swing components on the EDT without creating frames or opening file dialogs. */
class StreetWatchPanelTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-05T18:00:00Z"), ZoneOffset.UTC);
    private static final List<String> CONTROLS = List.of("permits", "impacts", "streets", "borough", "watchlist",
            "permitsBrowse", "impactsBrowse", "watchlistBrowse", "watchlistRemove", "search");
    @TempDir Path temporary;

    @Test
    void initialStateIsReadyWithEmptyInputsAndCopyableReadOnlyOutput() throws Exception {
        StreetWatchPanel panel = onEdt(StreetWatchPanel::new);
        runOnEdt(() -> {
            assertEquals("Ready", status(panel).getText());
            for (String name : List.of("permits", "impacts", "streets", "borough", "watchlist", "report", "messages")) {
                assertEquals("", text(panel, name).getText());
            }
            assertControlsEnabled(panel, true);
            assertFalse(text(panel, "report").isEditable());
            assertFalse(text(panel, "messages").isEditable());
            assertTrue(text(panel, "report").isEnabled());
            assertTrue(text(panel, "report").isFocusable());
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"permits", "impacts"})
    void missingRequiredPathFailsBeforeRunningTheAdapter(String missing) throws Exception {
        StreetWatchPanel panel = panelThatMustNotSearch();
        fillValidInputs(panel);
        setText(panel, missing, " ");
        searchAndWait(panel);
        assertFailed(panel, "Select both");
    }

    @Test
    void missingSearchAndWatchlistFailsBeforeRunningTheAdapter() throws Exception {
        StreetWatchPanel panel = panelThatMustNotSearch();
        fillValidInputs(panel);
        setText(panel, "streets", " \n\t\n");
        searchAndWait(panel);
        assertFailed(panel, "at least one street search");
    }

    @Test
    void invalidPathSyntaxIsDisplayedWithoutEscapingTheEventHandler() throws Exception {
        StreetWatchPanel panel = panelThatMustNotSearch();
        fillValidInputs(panel);
        setText(panel, "permits", "bad\u0000path.csv");
        searchAndWait(panel);
        assertFailed(panel, "");
        assertFalse(readText(panel, "messages").isBlank());
    }

    @Test
    void multipleStreetSearchesAndBoroughDisplayTheExactAdapterReport() throws Exception {
        GuiSearchRunner runner = new GuiSearchRunner(CLOCK);
        StreetWatchPanel panel = onEdt(() -> new StreetWatchPanel(runner::search));
        fillValidInputs(panel);
        setText(panel, "streets", "EGLISE\nsainte-catherine\n");
        setText(panel, "borough", "VILLE–MARIE");
        searchAndWait(panel);

        GuiSearchRunner.Result expected = runner.search(fixture("permits.csv"), fixture("impacts.csv"),
                List.of("EGLISE", "sainte-catherine"), Optional.of("VILLE–MARIE"), Optional.empty());
        assertEquals(expected.report(), readText(panel, "report"));
        assertTrue(readText(panel, "report").contains("matching impacts: 3"));
        assertEquals("Completed", readStatus(panel));
        assertEquals("No validation warnings or errors.", readText(panel, "messages"));
        runOnEdt(() -> {
            JTextComponent report = text(panel, "report");
            report.selectAll();
            assertEquals(expected.report(), report.getSelectedText());
            assertControlsEnabled(panel, true);
        });
    }

    @Test
    void linesRemainLiteralSeparateTermsAndBlankBoroughMeansAll() throws Exception {
        AtomicBoolean called = new AtomicBoolean();
        StreetWatchPanel panel = onEdt(() -> new StreetWatchPanel((permits, impacts, streets, borough, watchlist) -> {
            assertFalse(SwingUtilities.isEventDispatchThread());
            assertEquals(List.of("  EGLISE  ", "#literal", "Sainte-Catherine, Ontario", "\"quoted\"", "eglise --snapshot file.zip"), streets);
            assertEquals(Optional.empty(), borough);
            assertEquals(Optional.empty(), watchlist);
            called.set(true);
            return new GuiSearchRunner.Result(0, "literal searches", "");
        }));
        fillValidInputs(panel);
        setText(panel, "streets", "  EGLISE  \r\n\n#literal\rSainte-Catherine, Ontario\n\"quoted\"\neglise --snapshot file.zip\n");
        setText(panel, "borough", " \t");
        searchAndWait(panel);
        assertTrue(called.get());
        assertEquals("Completed", readStatus(panel));
    }

    @Test
    void watchlistOnlySearchWithSpacesIsReadOnlyAndCanBeRemoved() throws Exception {
        Path permits = Files.copy(fixture("permits.csv"), temporary.resolve("permit observations.csv"));
        Path impacts = Files.copy(fixture("impacts.csv"), temporary.resolve("impact observations.csv"));
        Path watchlist = temporary.resolve("my streets.txt");
        Files.writeString(watchlist, "# synthetic searches\nSainte-Catherine\neglise\n");
        byte[] permitsBefore = Files.readAllBytes(permits);
        byte[] impactsBefore = Files.readAllBytes(impacts);
        byte[] watchlistBefore = Files.readAllBytes(watchlist);
        StreetWatchPanel panel = onEdt(StreetWatchPanel::new);
        setText(panel, "permits", permits.toString());
        setText(panel, "impacts", impacts.toString());
        setText(panel, "watchlist", watchlist.toString());
        searchAndWait(panel);
        assertEquals("Completed", readStatus(panel));
        assertTrue(readText(panel, "report").contains("matching impacts: 4"));
        assertArrayEquals(permitsBefore, Files.readAllBytes(permits));
        assertArrayEquals(impactsBefore, Files.readAllBytes(impacts));
        assertArrayEquals(watchlistBefore, Files.readAllBytes(watchlist));
        try (var files = Files.list(temporary)) {
            assertEquals(3, files.count());
        }
        runOnEdt(() -> {
            button(panel, "watchlistRemove").doClick(0);
            assertEquals("", text(panel, "watchlist").getText());
        });
        searchAndWait(panel);
        assertFailed(panel, "at least one street search");
    }

    @Test
    void explicitStreetsCombineWithWatchlistUsingOr() throws Exception {
        Path watchlist = temporary.resolve("watchlist.txt");
        Files.writeString(watchlist, "Sainte-Catherine\n");
        StreetWatchPanel panel = onEdt(StreetWatchPanel::new);
        fillValidInputs(panel);
        setText(panel, "watchlist", watchlist.toString());
        searchAndWait(panel);
        assertEquals("Completed", readStatus(panel));
        assertTrue(readText(panel, "report").contains("matching impacts: 4"));
        assertTrue(readText(panel, "report").contains("[\"eglise\", \"Sainte-Catherine\"]"));
    }

    @Test
    void zeroMatchesIsCompletedRatherThanFailed() throws Exception {
        StreetWatchPanel panel = onEdt(StreetWatchPanel::new);
        fillValidInputs(panel);
        setText(panel, "streets", "not a matching street");
        searchAndWait(panel);
        assertEquals("Completed", readStatus(panel));
        assertTrue(readText(panel, "report").contains("matching impacts: 0"));
        assertTrue(readText(panel, "report").contains("No matching announced impacts"));
    }

    @Test
    void warningsRemainVisibleBesideTheCompleteReport() throws Exception {
        GuiSearchRunner runner = new GuiSearchRunner(CLOCK);
        StreetWatchPanel panel = onEdt(() -> new StreetWatchPanel(runner::search));
        fillValidInputs(panel);
        Path permits = fixture("permits-duplicate.csv");
        Path impacts = fixture("impacts-duplicate.csv");
        setText(panel, "permits", permits.toString());
        setText(panel, "impacts", impacts.toString());
        searchAndWait(panel);
        GuiSearchRunner.Result expected = runner.search(permits, impacts, List.of("eglise"), Optional.empty(), Optional.empty());
        assertEquals("Completed with warnings", readStatus(panel));
        assertEquals(expected.report(), readText(panel, "report"));
        assertEquals(expected.diagnostics(), readText(panel, "messages"));
        runOnEdt(() -> assertControlsEnabled(panel, true));
    }

    @ParameterizedTest
    @CsvSource({"impacts-unmatched.csv, UNMATCHED_REFERENCE", "impacts-invalid-utf8.csv, INVALID_UTF8"})
    void rejectedImportsShowUnalteredDiagnosticsAndRestoreControls(String impactFile, String code) throws Exception {
        GuiSearchRunner runner = new GuiSearchRunner(CLOCK);
        StreetWatchPanel panel = onEdt(() -> new StreetWatchPanel(runner::search));
        fillValidInputs(panel);
        setText(panel, "impacts", fixture(impactFile).toString());
        searchAndWait(panel);
        assertFailed(panel, code);
        GuiSearchRunner.Result expected = runner.search(fixture("permits.csv"), fixture(impactFile),
                List.of("eglise"), Optional.empty(), Optional.empty());
        assertEquals(expected.diagnostics(), readText(panel, "messages"));
    }

    @Test
    void missingFileUsesExistingReadDiagnostics() throws Exception {
        StreetWatchPanel panel = onEdt(StreetWatchPanel::new);
        fillValidInputs(panel);
        setText(panel, "impacts", temporary.resolve("missing.csv").toString());
        searchAndWait(panel);
        assertFailed(panel, "READ_FAILED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\u0301", "--snapshot"})
    void invalidNonblankSearchIsRejectedByExistingValidation(String term) throws Exception {
        StreetWatchPanel panel = onEdt(StreetWatchPanel::new);
        fillValidInputs(panel);
        setText(panel, "streets", term);
        searchAndWait(panel);
        assertFailed(panel, "Invalid command:");
    }

    @Test
    void invalidWatchlistStillRejectsSearchWithValidExplicitStreets() throws Exception {
        Path watchlist = temporary.resolve("bad.txt");
        Files.writeString(watchlist, "eglise\n\u0301\n");
        StreetWatchPanel panel = onEdt(StreetWatchPanel::new);
        fillValidInputs(panel);
        setText(panel, "watchlist", watchlist.toString());
        searchAndWait(panel);
        assertFailed(panel, "line 2");
    }

    @Test
    void processingRunsOffEdtClearsStaleOutputAndPreventsDuplicateSearches() throws Exception {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        AtomicBoolean background = new AtomicBoolean();
        StreetWatchPanel panel = onEdt(() -> new StreetWatchPanel((permits, impacts, streets, borough, watchlist) -> {
            calls.incrementAndGet();
            background.set(!SwingUtilities.isEventDispatchThread());
            entered.countDown();
            try {
                if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Test did not release worker");
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(ex);
            }
            return new GuiSearchRunner.Result(0, "new report", "");
        }));
        fillValidInputs(panel);
        setText(panel, "report", "old report");
        setText(panel, "messages", "old diagnostics");
        CountDownLatch finished = new CountDownLatch(1);
        AtomicBoolean completionOnEdt = new AtomicBoolean();
        runOnEdt(() -> {
            status(panel).addPropertyChangeListener("text", event -> {
                if ("Completed".equals(event.getNewValue())) {
                    completionOnEdt.set(SwingUtilities.isEventDispatchThread());
                    finished.countDown();
                }
            });
            button(panel, "search").doClick(0);
        });
        try {
            assertTrue(entered.await(10, TimeUnit.SECONDS));
            runOnEdt(() -> {
                assertEquals("Processing", status(panel).getText());
                assertControlsEnabled(panel, false);
                assertEquals("", text(panel, "report").getText());
                assertEquals("", text(panel, "messages").getText());
                button(panel, "search").doClick(0);
            });
            assertTrue(background.get());
            assertEquals(1, calls.get());
        } finally {
            release.countDown();
        }
        assertTrue(finished.await(10, TimeUnit.SECONDS));
        assertTrue(completionOnEdt.get());
        assertEquals("new report", readText(panel, "report"));
        runOnEdt(() -> assertControlsEnabled(panel, true));
    }

    @Test
    void unexpectedExceptionIsReportedAndAnotherSearchCanSucceed() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        StreetWatchPanel panel = onEdt(() -> new StreetWatchPanel((permits, impacts, streets, borough, watchlist) -> {
            if (calls.incrementAndGet() == 1) throw new IllegalStateException("synthetic failure");
            return new GuiSearchRunner.Result(0, "recovered report", "");
        }));
        fillValidInputs(panel);
        searchAndWait(panel);
        assertFailed(panel, "Unexpected search failure (IllegalStateException): synthetic failure");
        searchAndWait(panel);
        assertEquals("Completed", readStatus(panel));
        assertEquals("recovered report", readText(panel, "report"));
        assertFalse(readText(panel, "messages").contains("synthetic failure"));
        runOnEdt(() -> assertControlsEnabled(panel, true));
    }

    private static StreetWatchPanel panelThatMustNotSearch() throws Exception {
        return onEdt(() -> new StreetWatchPanel((permits, impacts, streets, borough, watchlist) -> {
            throw new AssertionError("Input should have been rejected before searching");
        }));
    }

    private static void fillValidInputs(StreetWatchPanel panel) throws Exception {
        setText(panel, "permits", fixture("permits.csv").toString());
        setText(panel, "impacts", fixture("impacts.csv").toString());
        setText(panel, "streets", "eglise");
    }

    private static void assertFailed(StreetWatchPanel panel, String diagnostic) throws Exception {
        assertEquals("Failed", readStatus(panel));
        assertEquals("", readText(panel, "report"));
        assertTrue(readText(panel, "messages").contains(diagnostic));
        runOnEdt(() -> assertControlsEnabled(panel, true));
    }

    private static void searchAndWait(StreetWatchPanel panel) throws Exception {
        CountDownLatch finished = new CountDownLatch(1);
        PropertyChangeListener listener = event -> {
            if (List.of("Completed", "Completed with warnings", "Failed").contains(event.getNewValue())) finished.countDown();
        };
        runOnEdt(() -> {
            status(panel).addPropertyChangeListener("text", listener);
            button(panel, "search").doClick(0);
        });
        try {
            assertTrue(finished.await(10, TimeUnit.SECONDS), "Search did not finish");
        } finally {
            runOnEdt(() -> status(panel).removePropertyChangeListener("text", listener));
        }
    }

    private static void assertControlsEnabled(StreetWatchPanel panel, boolean enabled) {
        for (String name : CONTROLS) assertEquals(enabled, find(panel, name).isEnabled(), name);
    }

    private static void setText(StreetWatchPanel panel, String name, String value) throws Exception {
        runOnEdt(() -> text(panel, name).setText(value));
    }

    private static String readText(StreetWatchPanel panel, String name) throws Exception {
        return onEdt(() -> text(panel, name).getText());
    }

    private static String readStatus(StreetWatchPanel panel) throws Exception {
        return onEdt(() -> status(panel).getText());
    }

    private static JLabel status(StreetWatchPanel panel) { return (JLabel) find(panel, "status"); }
    private static JButton button(StreetWatchPanel panel, String name) { return (JButton) find(panel, name); }
    private static JTextComponent text(StreetWatchPanel panel, String name) { return (JTextComponent) find(panel, name); }

    private static JComponent find(Container parent, String name) {
        for (Component child : parent.getComponents()) {
            if (name.equals(child.getName())) return (JComponent) child;
            if (child instanceof Container container) {
                JComponent found = find(container, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    // Actions run on the EDT but do not need to return a value to the test.
    private static void runOnEdt(Runnable action) throws Exception {
        onEdt(() -> {
            action.run();
            return null;
        });
    }

    private static <T> T onEdt(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }
}
