package ca.streetwatch;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Validation result, including the exact bytes that were validated. */
public final class ImportResult {
    public record JoinedImpact(Permit permit, StreetImpact impact) { }

    private final Map<String, Permit> permits;
    private final List<StreetImpact> impacts;
    private final List<JoinedImpact> joinedImpacts;
    private final List<Diagnostic> diagnostics;
    private final Map<Long, StreetImpact.ObservationKey> impactKeys;
    private final byte[] permitsCsv;
    private final byte[] impactsCsv;

    ImportResult(Map<String, Permit> permits, List<StreetImpact> impacts,
                 List<JoinedImpact> joinedImpacts, List<Diagnostic> diagnostics,
                 byte[] permitsCsv, byte[] impactsCsv,
                 Map<Long, StreetImpact.ObservationKey> impactKeys) {
        this.permits = Collections.unmodifiableMap(new LinkedHashMap<>(permits));
        this.impacts = List.copyOf(impacts);
        this.joinedImpacts = List.copyOf(joinedImpacts);
        this.diagnostics = List.copyOf(diagnostics);
        this.impactKeys = Map.copyOf(impactKeys);
        this.permitsCsv = permitsCsv.clone();
        this.impactsCsv = impactsCsv.clone();
    }

    public boolean valid() {
        return diagnostics.stream().noneMatch(d -> d.severity() == Diagnostic.Severity.ERROR);
    }

    public Map<String, Permit> permits() { return permits; }
    public List<StreetImpact> impacts() { return impacts; }
    public List<JoinedImpact> joinedImpacts() { return joinedImpacts; }
    public List<Diagnostic> diagnostics() { return diagnostics; }

    // Record numbers locate raw cells within this import only; they are not comparison identity.
    StreetImpact.ObservationKey impactKey(StreetImpact impact) {
        return impactKeys.get(impact.sourceRecord());
    }

    // Defensive copies prevent a caller changing the validated bytes before saving.
    byte[] permitsCsv() { return permitsCsv.clone(); }
    byte[] impactsCsv() { return impactsCsv.clone(); }
}
