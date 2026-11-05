package ca.streetwatch;

import java.io.PrintWriter;
import java.text.Normalizer;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class Report {
    private static final DateTimeFormatter LOCAL_TIME = DateTimeFormatter.ISO_OFFSET_DATE_TIME
            .withZone(ZoneId.of("America/Toronto"));

    private Report() { }

    public static List<ImportResult.JoinedImpact> matches(ImportResult result, List<String> streets,
                                                         Optional<String> borough) {
        if (!result.valid()) {
            throw new IllegalArgumentException("Cannot report a rejected import.");
        }
        List<String> searches = streets.stream().map(Report::normalize).toList();
        if (searches.isEmpty() || searches.stream().anyMatch(String::isBlank)
                || borough.map(Report::normalize).filter(String::isBlank).isPresent()) {
            throw new IllegalArgumentException("Street and borough filters must not be blank.");
        }
        List<ImportResult.JoinedImpact> matches = new ArrayList<>();
        for (ImportResult.JoinedImpact entry : result.joinedImpacts()) {
            String streetName = normalize(entry.impact().streetName());
            boolean matchesStreet = false;
            for (String search : searches) {
                if (streetName.contains(search)) {
                    matchesStreet = true;
                    break; // OR matching: one matching term is enough for this observation.
                }
            }
            if (!matchesStreet) {
                continue;
            }
            if (borough.isPresent()
                    && !normalize(entry.permit().borough()).equals(normalize(borough.get()))) {
                continue;
            }
            matches.add(entry);
        }
        matches.sort(Comparator.comparing((ImportResult.JoinedImpact e) -> e.impact().streetName())
                .thenComparing(e -> e.permit().id())
                .thenComparing(e -> e.impact().fromStreet())
                .thenComparing(e -> e.impact().toStreet())
                .thenComparingLong(e -> e.impact().sourceRecord()));
        return List.copyOf(matches);
    }

    public static void write(ImportResult result, List<String> streets, Optional<String> borough, PrintWriter out) {
        List<ImportResult.JoinedImpact> matches = matches(result, streets, borough);
        out.println("StreetWatch Montréal - announced roadwork");
        out.println("Street filters (OR): " + streets.stream().map(Report::quote).toList());
        out.println("Baseline only: historical changes are not evaluated.");
        out.printf("Permits: %d | impact rows: %d | matching impacts: %d%n",
                result.permits().size(), result.impacts().size(), matches.size());
        out.println("Announced intervals are not a statement that work is active right now.");
        for (ImportResult.JoinedImpact entry : matches) {
            Permit permit = entry.permit();
            StreetImpact impact = entry.impact();
            out.println();
            out.printf("- %s | %s%n", display(impact.streetName()), display(permit.borough()));
            out.printf("  Permit: %s [id=%s]%n", display(permit.number()), display(permit.id()));
            out.printf("  Segment: %s -> %s%n", display(impact.fromStreet()), display(impact.toStreet()));
            out.printf("  Announced interval (America/Toronto): %s to %s%n",
                    LOCAL_TIME.format(permit.startsAt()), LOCAL_TIME.format(permit.endsAt()));
            out.printf("  Road: %s | Sidewalk: %s | Bike path: %s%n",
                    display(impact.roadImpact()), display(impact.sidewalkImpact()), display(impact.bikePathImpact()));
            out.printf("  Status: %s | Reason: %s%n", display(permit.status()), display(permit.reason()));
            out.printf("  Source load_date: %s (source-field meaning not independently verified)%n",
                    permit.sourceLoadDate().map(Object::toString).orElse("not supplied"));
            out.printf("  Impact CSV data record: %d%n", impact.sourceRecord());
        }
        if (matches.isEmpty()) {
            out.println("No matching announced impacts in this imported snapshot.");
        }
        out.println();
        out.println("Schema/data reference: Ville de Montréal, Entraves et travaux en cours; CC BY 4.0.");
        out.println("Report transformation: joined, filtered and formatted; no city endorsement implied.");
        out.println(SnapshotStore.DATASET_URL);
        out.println(SnapshotStore.LICENSE_URL);
        out.flush();
    }

    static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("[‐‑‒–—]", "-")
                .toLowerCase(Locale.ROOT).strip().replaceAll("\\s+", " ");
    }

    static String display(String value) {
        String clean = value.replaceAll("[\\p{Cntrl}]", " ").strip();
        return clean.isBlank() ? "not supplied" : clean;
    }

    // Shared with comparison output so effective terms and raw values stay clearly quoted.
    static String quote(String value) {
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
