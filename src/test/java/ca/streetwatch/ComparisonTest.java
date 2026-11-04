package ca.streetwatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static ca.streetwatch.TestFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

class ComparisonTest {
    @TempDir Path temporary;

    private static Comparison.Result all(ImportResult before, ImportResult after) {
        return new Comparison().compare(before, after, List.of("rue"), Optional.empty());
    }

    @Test
    void classifiesPermitsAndReportsEveryChangedFieldSeparately() throws Exception {
        Comparison.Result result = all(comparisonBaseline(), comparisonCandidate());
        assertEquals(new Comparison.Counts(1, 1, 1, 1), result.permitCounts());
        Comparison.PermitEntry changed = result.permits().stream().filter(p -> p.id().equals("permit-A")).findFirst().orElseThrow();
        assertEquals(Comparison.Kind.CHANGED, changed.kind());
        assertEquals(List.of(
                new Comparison.FieldChange("borough", "Ville-Marie", "Verdun"),
                new Comparison.FieldChange("announced_start", "2026-11-02T14:00:00Z", "2026-11-03T14:00:00Z"),
                new Comparison.FieldChange("announced_end", "2026-11-05T21:00:00Z", "2026-11-06T21:00:00Z"),
                new Comparison.FieldChange("status", "Permis émis", "Statut synthétique révisé"),
                new Comparison.FieldChange("reason", "Réfection, trottoir", "Raison synthétique révisée"),
                new Comparison.FieldChange("source_load_date", "2026-11-01T00:00:00Z", "2026-11-02T00:00:00Z")
        ), changed.fields());
        assertEquals(List.of(1L, 2L, 3L), changed.baselineImpactRecords());
        assertEquals(List.of(2L, 3L, 4L), changed.candidateImpactRecords());
        assertEquals(Comparison.Kind.NEW, result.permits().stream().filter(p -> p.id().equals("permit-new")).findFirst().orElseThrow().kind());
        assertEquals(Comparison.Kind.REMOVED, result.permits().stream().filter(p -> p.id().equals("permit-removed")).findFirst().orElseThrow().kind());
        assertEquals(Comparison.Kind.UNCHANGED, result.permits().stream().filter(p -> p.id().equals("0002")).findFirst().orElseThrow().kind());
    }

    @Test
    void changedImpactIdentityIsNewAndRemovedRatherThanAnInferredUpdate() throws Exception {
        Comparison.Result result = all(comparisonBaseline(), comparisonCandidate());
        assertEquals(new Comparison.Counts(2, 2, 0, 3), result.impactCounts());
        var eglise = result.impacts().stream().filter(i -> i.observation().streetName().contains("Église")).toList();
        assertEquals(List.of(Comparison.Kind.NEW, Comparison.Kind.REMOVED), eglise.stream().map(Comparison.ImpactEntry::kind).toList());
        assertEquals(3, eglise.get(0).candidate().orElseThrow().impact().sourceRecord());
        assertEquals(2, eglise.get(1).baseline().orElseThrow().impact().sourceRecord());
        assertTrue(result.hasChanges());
    }

    @ParameterizedTest
    @CsvSource({"id_request,0002", "streetid,new-street-id", "name,rue Autre",
            "fromname,rue Autre", "toname,rue Autre", "streetimpacttype,Autre impact",
            "sidewalk_blockedtype,Autre impact", "bikepath_blockedtype,Autre impact"})
    void everyIdentityFieldMustMatchExactly(String field, String replacement) throws Exception {
        Path edited = changeCell(temporary, "impacts.csv", 1, field, replacement);
        ImportResult after = new CsvImporter().read(fixture("permits.csv"), edited);
        assertTrue(after.valid());
        assertEquals(new Comparison.Counts(1, 1, 0, 3), all(valid(), after).impactCounts());
    }

    @ParameterizedTest
    @ValueSource(strings = {"streetid", "name", "fromname", "toname", "streetimpacttype", "sidewalk_blockedtype", "bikepath_blockedtype"})
    void rawWhitespaceDifferencesCannotDisappearThroughDisplayTrimming(String field) throws Exception {
        var before = valid();
        var key = before.impactKey(before.impacts().get(0));
        String old = switch (field) {
            case "streetid" -> key.sourceStreetId();
            case "name" -> key.streetName();
            case "fromname" -> key.fromStreet();
            case "toname" -> key.toStreet();
            case "streetimpacttype" -> key.roadImpact();
            case "sidewalk_blockedtype" -> key.sidewalkImpact();
            default -> key.bikePathImpact();
        };
        Path edited = changeCell(temporary, "impacts.csv", 1, field, old + " ");
        ImportResult after = new CsvImporter().read(fixture("permits.csv"), edited);
        assertTrue(after.valid());
        assertEquals(new Comparison.Counts(1, 1, 0, 3), all(before, after).impactCounts());
    }

    @Test
    void recordOrderOnlyChangesReferencesNotClassifications() throws Exception {
        List<String> lines = new ArrayList<>(Files.readAllLines(fixture("impacts.csv")));
        String header = lines.remove(0);
        Collections.reverse(lines); // This specific synthetic impact file has one physical line per record.
        lines.add(0, header);
        Path reordered = temporary.resolve("reordered.csv");
        Files.write(reordered, lines);
        Comparison.Result result = all(valid(), new CsvImporter().read(fixture("permits.csv"), reordered));
        assertEquals(new Comparison.Counts(0, 0, 0, 2), result.permitCounts());
        assertEquals(new Comparison.Counts(0, 0, 0, 4), result.impactCounts());
        assertFalse(result.hasChanges());
        assertEquals(4, result.impacts().get(0).baseline().orElseThrow().impact().sourceRecord());
        assertEquals(1, result.impacts().get(0).candidate().orElseThrow().impact().sourceRecord());
    }

    @Test
    void duplicateImpactMultiplicityIsPreservedInBothDirections() throws Exception {
        ImportResult duplicate = read("permits.csv", "impacts-duplicate.csv");
        assertEquals(new Comparison.Counts(1, 0, 0, 4), all(valid(), duplicate).impactCounts());
        assertEquals(new Comparison.Counts(0, 1, 0, 4), all(duplicate, valid()).impactCounts());
        assertEquals(new Comparison.Counts(0, 0, 0, 5), all(duplicate, duplicate).impactCounts());
        assertEquals(new Comparison.Counts(0, 0, 0, 2), all(valid(), read("permits-duplicate.csv", "impacts.csv")).permitCounts());
    }

    @Test
    void changingAFilterFieldDoesNotInventPermitOrImpactRemoval() throws Exception {
        Comparison.Result result = new Comparison().compare(comparisonBaseline(), comparisonCandidate(),
                List.of("SAINTE-CATHERINE"), Optional.of("ville–marie"));
        assertEquals(new Comparison.Counts(0, 0, 1, 0), result.permitCounts());
        assertEquals(new Comparison.Counts(0, 0, 0, 2), result.impactCounts());
        assertEquals(List.of(1L, 3L), result.permits().get(0).baselineImpactRecords());
        assertEquals(List.of(), result.permits().get(0).candidateImpactRecords());
        assertTrue(result.impacts().stream().allMatch(i -> i.baselineMatches() && !i.candidateMatches()));
    }

    @Test
    void filtersUseAccentsExactBoroughAndOrStreetsOnEachSide() throws Exception {
        Comparison.Result eglise = new Comparison().compare(comparisonBaseline(), comparisonCandidate(),
                List.of("eglise"), Optional.empty());
        assertEquals(new Comparison.Counts(0, 0, 1, 0), eglise.permitCounts());
        assertEquals(new Comparison.Counts(1, 1, 0, 0), eglise.impactCounts());
        Comparison.Result multiple = new Comparison().compare(comparisonBaseline(), comparisonCandidate(),
                List.of("Disparue", "Nouvelle"), Optional.of("VILLE-MARIE"));
        assertEquals(new Comparison.Counts(1, 1, 0, 0), multiple.permitCounts());
        assertEquals(new Comparison.Counts(1, 1, 0, 0), multiple.impactCounts());
        Comparison.Result none = new Comparison().compare(comparisonBaseline(), comparisonCandidate(),
                List.of("rue"), Optional.of("Ville"));
        assertEquals(List.of(), none.permits());
        assertEquals(List.of(), none.impacts());
        assertFalse(none.hasChanges());
    }

    @ParameterizedTest
    @ValueSource(strings = {"PERMIT-A", "permit-A "})
    void permitIdentityNeverCaseFoldsOrTrims(String changedId) throws Exception {
        Path permits = temporary.resolve("permits.csv");
        Path impacts = temporary.resolve("impacts.csv");
        Files.writeString(permits, Files.readString(fixture("permits.csv")).replace("permit-A,", changedId + ","));
        Files.writeString(impacts, Files.readString(fixture("impacts.csv")).replace("permit-A,", changedId + ","));
        ImportResult after = new CsvImporter().read(permits, impacts);
        assertTrue(after.valid());
        Comparison.Result result = all(valid(), after);
        assertEquals(new Comparison.Counts(1, 1, 0, 1), result.permitCounts());
        assertEquals(new Comparison.Counts(3, 3, 0, 1), result.impactCounts());
    }

    @Test
    void loadDateIsOnlyAReportedFieldDifference() throws Exception {
        Path permits = changeCell(temporary, "permits.csv", 1, "load_date", "");
        Comparison.Result result = all(valid(), new CsvImporter().read(permits, fixture("impacts.csv")));
        assertEquals(new Comparison.Counts(0, 0, 1, 1), result.permitCounts());
        assertEquals(new Comparison.Counts(0, 0, 0, 4), result.impactCounts());
        var changed = result.permits().stream().filter(p -> p.kind() == Comparison.Kind.CHANGED).findFirst().orElseThrow();
        assertEquals(List.of(new Comparison.FieldChange("source_load_date", "2026-11-01T00:00:00Z", "not supplied")), changed.fields());
    }

    @Test
    void unmodeledColumnsAndPermitNumberAreOutsideTheSpecifiedComparison() throws Exception {
        Path permits = changeCell(temporary, "permits.csv", 1, "permit_permit_id", "SYN-RENAMED");
        Path impacts = changeCell(temporary, "impacts.csv", 1, "length", "123.45");
        Comparison.Result result = all(valid(), new CsvImporter().read(permits, impacts));
        assertEquals(new Comparison.Counts(0, 0, 0, 2), result.permitCounts());
        assertEquals(new Comparison.Counts(0, 0, 0, 4), result.impactCounts());
        assertFalse(result.hasChanges());
    }

    @Test
    void rejectsComparisonWhenEitherSideIsInvalid() throws Exception {
        ImportResult rejected = read("permits.csv", "impacts-unmatched.csv");
        ImportResult accepted = valid();
        assertThrows(IllegalArgumentException.class, () -> all(rejected, accepted));
        assertThrows(IllegalArgumentException.class, () -> all(accepted, rejected));
    }
}
