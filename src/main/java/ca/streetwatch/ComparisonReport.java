package ca.streetwatch;

import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public final class ComparisonReport {
    private ComparisonReport() { }

    public static void write(Comparison.Result result, Path baseline, List<String> streets,
                             Optional<String> borough, PrintWriter out) {
        out.println("StreetWatch Montréal - local snapshot comparison");
        out.println("Baseline archive (read-only): " + quote(baseline.toString()));
        out.println("Street filters (OR): " + streets.stream().map(ComparisonReport::quote).toList());
        out.println("Borough filter: " + borough.map(ComparisonReport::quote).orElse("all"));
        out.println("Scope: entries matching the filters in either baseline or candidate; not every dataset change.");
        out.println("NEW/REMOVED describe presence in the supplied datasets, not real-world events.");
        out.println("CHANGED describes differing permit fields under the same exact ID; cross-day ID stability is unverified.");
        out.println("Impact observations use exact eight-field matching with duplicate counts preserved.");
        out.println("No non-identity impact fields are compared; record order is ignored and impact CHANGED remains zero.");
        out.println("A source_load_date difference is a source-field difference, not proof of when work changed.");
        counts("Matching permits", result.permitCounts(), out);
        counts("Matching impact observations", result.impactCounts(), out);
        out.println(result.hasChanges() ? "Matching changes found between the supplied baseline and candidate."
                : "No matching changes between the supplied baseline and candidate.");
        if (result.permits().isEmpty() && result.impacts().isEmpty()) {
            out.println("No entries match the filters on either side.");
        }
        for (Comparison.PermitEntry entry : result.permits()) {
            out.printf("%n%s permit id=%s%n", entry.kind(), quote(entry.id()));
            out.printf("  Matching impact data records: baseline=%s | candidate=%s%n",
                    entry.baselineImpactRecords(), entry.candidateImpactRecords());
            for (Comparison.FieldChange field : entry.fields()) {
                out.printf("  %s: baseline=%s -> candidate=%s%n", field.field(), quote(field.baseline()), quote(field.candidate()));
            }
        }
        for (Comparison.ImpactEntry entry : result.impacts()) {
            StreetImpact.ObservationKey key = entry.observation();
            out.printf("%n%s impact observation | permit id=%s%n", entry.kind(), quote(key.permitId()));
            out.printf("  Impact data record: baseline=%s | candidate=%s%n",
                    entry.baseline().map(e -> Long.toString(e.impact().sourceRecord())).orElse("absent"),
                    entry.candidate().map(e -> Long.toString(e.impact().sourceRecord())).orElse("absent"));
            out.printf("  Matches filter: baseline=%s | candidate=%s%n", entry.baselineMatches(), entry.candidateMatches());
            out.printf("  streetid=%s | name=%s | from=%s | to=%s%n",
                    quote(key.sourceStreetId()), quote(key.streetName()), quote(key.fromStreet()), quote(key.toStreet()));
            out.printf("  road=%s | sidewalk=%s | bike_path=%s%n",
                    quote(key.roadImpact()), quote(key.sidewalkImpact()), quote(key.bikePathImpact()));
        }
        out.println();
        out.println("Schema/data reference: Ville de Montréal, Entraves et travaux en cours; CC BY 4.0.");
        out.println("Report transformation: validated, joined, compared, filtered and formatted; no city endorsement implied.");
        out.println(SnapshotStore.DATASET_URL);
        out.println(SnapshotStore.LICENSE_URL);
        out.flush();
    }

    private static void counts(String label, Comparison.Counts counts, PrintWriter out) {
        out.printf("%s: NEW=%d | REMOVED=%d | CHANGED=%d | UNCHANGED=%d%n",
                label, counts.added(), counts.removed(), counts.changed(), counts.unchanged());
    }

    // Quotes and escapes preserve visible whitespace differences without terminal control codes.
    private static String quote(String value) {
        StringBuilder text = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> text.append("\\\\");
                case '"' -> text.append("\\\"");
                case '\n' -> text.append("\\n");
                case '\r' -> text.append("\\r");
                case '\t' -> text.append("\\t");
                default -> {
                    if (Character.isISOControl(c)) text.append(String.format("\\u%04x", (int) c));
                    else text.append(c);
                }
            }
        }
        return text.append('"').toString();
    }
}
