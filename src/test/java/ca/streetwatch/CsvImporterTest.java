package ca.streetwatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static ca.streetwatch.TestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class CsvImporterTest {
    @TempDir Path temporary;

    @Test
    void preservesOneToManyAndMultipleSegmentsOnTheSameStreet() throws Exception {
        ImportResult result = valid();
        assertTrue(result.valid());
        assertEquals(List.of(), result.diagnostics());
        assertEquals(2, result.permits().size());
        assertEquals(4, result.impacts().size());
        assertEquals(4, result.joinedImpacts().size());
        assertEquals(3, result.joinedImpacts().stream().filter(e -> e.permit().id().equals("permit-A")).count());
        assertEquals(2, result.joinedImpacts().stream().filter(e -> e.permit().id().equals("permit-A"))
                .filter(e -> e.impact().streetName().equals("rue Sainte-Catherine Est")).count());
        assertEquals("SYN-002", result.permits().get("0002").number());
    }

    @Test
    void parsesAccentsQuotedCommasMultilineRecordsAndBlankOptionalFields() throws Exception {
        ImportResult result = valid();
        assertTrue(result.valid());
        assertEquals("Réfection, trottoir", result.permits().get("permit-A").reason());
        assertEquals("Barré, côté nord", result.impacts().get(0).sidewalkImpact());
        assertEquals("rue de l'Église", result.impacts().get(1).streetName());
        assertEquals("", result.impacts().get(1).fromStreet());
        assertEquals("", result.impacts().get(1).toStreet());
        assertEquals(Optional.empty(), result.permits().get("0002").sourceLoadDate());
        // An embedded newline in occupancy_name must not create an extra permit record.
        assertEquals(2, result.permits().size());
        assertTrue(new String(result.permitsCsv(), StandardCharsets.UTF_8).contains("Accès maintenu"));
    }

    @Test
    void collapsesIdenticalPermitsButPreservesIdenticalImpactObservations() throws Exception {
        ImportResult result = read("permits-duplicate.csv", "impacts-duplicate.csv");
        assertTrue(result.valid());
        assertEquals(2, result.permits().size());
        assertEquals(5, result.impacts().size());
        assertEquals(5, result.joinedImpacts().size());
        assertEquals(List.of("DUPLICATE_PERMIT", "DUPLICATE_IMPACT"), codes(result));
        assertTrue(result.diagnostics().stream().allMatch(d -> d.severity() == Diagnostic.Severity.WARNING));
        assertEquals(3, result.diagnostics().get(0).record());
        assertEquals(5, result.diagnostics().get(1).record());
    }

    @Test
    void rejectsConflictingIdsEvenWhenOnlyAnUnmodeledColumnDiffers() throws Exception {
        ImportResult result = read("permits-conflict.csv", "impacts.csv");
        assertFalse(result.valid());
        assertEquals(List.of("CONFLICTING_PERMIT"), codes(result));
        assertThrows(IllegalArgumentException.class,
                () -> Report.matches(result, List.of("rue"), Optional.empty()));
    }

    @Test
    void permitNumberIsNotTheJoinKey() throws Exception {
        ImportResult result = read("permits-reused-number.csv", "impacts.csv");
        assertTrue(result.valid());
        assertEquals(2, result.permits().size());
        assertEquals(4, result.joinedImpacts().size());
        assertEquals(List.of("REUSED_PERMIT_NUMBER"), codes(result));
    }

    @Test
    void unmatchedReferenceRejectsTheWholeCandidate() throws Exception {
        ImportResult result = read("permits.csv", "impacts-unmatched.csv");
        assertFalse(result.valid());
        assertEquals(5, result.impacts().size());
        assertEquals(4, result.joinedImpacts().size());
        assertEquals(List.of("UNMATCHED_REFERENCE"), codes(result));
        assertEquals(5, result.diagnostics().get(0).record());
        assertTrue(result.diagnostics().get(0).message().contains("missing-parent"));
    }

    @ParameterizedTest
    @CsvSource({"permits-missing-header.csv,impacts.csv,id", "permits.csv,impacts-missing-header.csv,name"})
    void missingRequiredHeadersAreExplicit(String permits, String impacts, String missing) throws Exception {
        ImportResult result = read(permits, impacts);
        assertFalse(result.valid());
        Diagnostic issue = result.diagnostics().stream().filter(d -> d.code().equals("MISSING_HEADERS")).findFirst().orElseThrow();
        assertTrue(issue.message().endsWith(missing));
        assertEquals(0, issue.record());
    }

    @Test
    void reportsInvalidDatesBlankRequiredFieldsAndConsequentUnmatchedReferences() throws Exception {
        ImportResult result = read("permits-invalid.csv", "impacts.csv");
        assertFalse(result.valid());
        assertEquals(0, result.permits().size());
        assertEquals(1, codes(result).stream().filter("INVALID_DATE"::equals).count());
        assertEquals(2, codes(result).stream().filter("REQUIRED_VALUE"::equals).count());
        assertEquals(4, codes(result).stream().filter("UNMATCHED_REFERENCE"::equals).count());
        assertEquals(7, result.diagnostics().size());
    }

    @Test
    void blankImpactIdAndNameAreNotSilentlyAccepted() throws Exception {
        ImportResult result = read("permits.csv", "impacts-invalid.csv");
        assertFalse(result.valid());
        assertEquals(List.of("REQUIRED_VALUE", "REQUIRED_VALUE"), codes(result));
        assertEquals(0, result.impacts().size());
    }

    @ParameterizedTest
    @CsvSource({"impacts-malformed.csv,MALFORMED_CSV", "impacts-short-row.csv,COLUMN_COUNT",
            "impacts-duplicate-header.csv,INVALID_HEADER", "impacts-invalid-utf8.csv,INVALID_UTF8"})
    void malformedSourcesProduceSpecificDiagnostics(String impacts, String expectedCode) throws Exception {
        ImportResult result = read("permits.csv", impacts);
        assertFalse(result.valid());
        assertEquals(List.of(expectedCode), codes(result));
    }

    @Test
    void acceptsAnOptionalUtf8Bom() throws Exception {
        ImportResult result = read("permits-bom.csv", "impacts.csv");
        assertTrue(result.valid());
        assertEquals(2, result.permits().size());
        assertEquals(4, result.joinedImpacts().size());
    }

    @Test
    void rejectsHeaderOnlyInputs() throws Exception {
        ImportResult result = read("permits-empty.csv", "impacts-empty.csv");
        assertFalse(result.valid());
        assertEquals(List.of("EMPTY_DATA", "EMPTY_DATA"), codes(result));
    }

    @Test
    void missingFilesHaveReadDiagnostics() throws Exception {
        ImportResult result = new CsvImporter().read(temporary.resolve("missing.csv"), fixture("impacts.csv"));
        assertFalse(result.valid());
        assertEquals("READ_FAILED", result.diagnostics().get(0).code());
        assertEquals(4, codes(result).stream().filter("UNMATCHED_REFERENCE"::equals).count());
    }

    @Test
    void doesNotCaseFoldOrTrimOpaqueJoinIds() throws Exception {
        Path changed = temporary.resolve("impacts.csv");
        Files.writeString(changed, Files.readString(fixture("impacts.csv")).replace("permit-A,", "PERMIT-A ,"));
        ImportResult result = new CsvImporter().read(fixture("permits.csv"), changed);
        assertFalse(result.valid());
        assertEquals(3, codes(result).stream().filter("UNMATCHED_REFERENCE"::equals).count());
        assertEquals("PERMIT-A ", result.impacts().get(0).permitId());
        assertEquals(1, result.joinedImpacts().size());
        assertEquals("0002", result.joinedImpacts().get(0).permit().id());
    }

    @ParameterizedTest
    @CsvSource({"2026-11-02T14:00:00,INVALID_DATE", "2026-11-07T14:00:00Z,INVALID_INTERVAL"})
    void requiresTimezoneAndOrderedIntervals(String replacement, String expectedCode) throws Exception {
        Path changed = temporary.resolve("permits.csv");
        Files.writeString(changed, Files.readString(fixture("permits.csv"))
                .replace("2026-11-02T14:00:00Z", replacement));
        ImportResult result = new CsvImporter().read(changed, fixture("impacts.csv"));
        assertFalse(result.valid());
        assertEquals(2, codes(result).stream().filter(expectedCode::equals).count());
    }

    @Test
    void acceptsEquivalentExplicitOffsetTimestamps() throws Exception {
        Path changed = temporary.resolve("permits.csv");
        Files.writeString(changed, Files.readString(fixture("permits.csv"))
                .replace("2026-11-02T14:00:00Z", "2026-11-02T09:00:00-05:00"));
        ImportResult result = new CsvImporter().read(changed, fixture("impacts.csv"));
        assertTrue(result.valid());
        assertEquals(Instant.parse("2026-11-02T14:00:00Z"), result.permits().get("permit-A").startsAt());
    }

    @Test
    void aPresentButInvalidOptionalLoadDateIsRejected() throws Exception {
        Path changed = temporary.resolve("permits.csv");
        Files.writeString(changed, Files.readString(fixture("permits.csv"))
                .replace("2026-11-01T00:00:00Z", "not-a-date"));
        ImportResult result = new CsvImporter().read(changed, fixture("impacts.csv"));
        assertFalse(result.valid());
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.code().equals("INVALID_DATE") && d.message().startsWith("load_date")));
    }

    private static List<String> codes(ImportResult result) {
        return result.diagnostics().stream().map(Diagnostic::code).toList();
    }
}
