package ca.streetwatch;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/** Differences between supplied observations, not evidence of real-world events. */
public final class Comparison {
    public enum Kind { NEW, REMOVED, CHANGED, UNCHANGED }

    public record FieldChange(String field, String baseline, String candidate) { }

    public record PermitEntry(Kind kind, String id, List<FieldChange> fields,
                              List<Long> baselineImpactRecords, List<Long> candidateImpactRecords) {
        public PermitEntry {
            fields = List.copyOf(fields);
            baselineImpactRecords = List.copyOf(baselineImpactRecords);
            candidateImpactRecords = List.copyOf(candidateImpactRecords);
        }
    }

    public record ImpactEntry(Kind kind, StreetImpact.ObservationKey observation,
                              Optional<ImportResult.JoinedImpact> baseline,
                              Optional<ImportResult.JoinedImpact> candidate,
                              boolean baselineMatches, boolean candidateMatches) { }

    public record Counts(int added, int removed, int changed, int unchanged) {
        static Counts of(List<Kind> kinds) {
            int added = 0, removed = 0, changed = 0, unchanged = 0;
            for (Kind kind : kinds) {
                switch (kind) {
                    case NEW -> added++;
                    case REMOVED -> removed++;
                    case CHANGED -> changed++;
                    case UNCHANGED -> unchanged++;
                }
            }
            return new Counts(added, removed, changed, unchanged);
        }

        public boolean hasChanges() { return added + removed + changed > 0; }
    }

    public record Result(List<PermitEntry> permits, List<ImpactEntry> impacts) {
        public Result {
            permits = List.copyOf(permits);
            impacts = List.copyOf(impacts);
        }

        public Counts permitCounts() { return Counts.of(permits.stream().map(PermitEntry::kind).toList()); }
        public Counts impactCounts() { return Counts.of(impacts.stream().map(ImpactEntry::kind).toList()); }
        public boolean hasChanges() { return permitCounts().hasChanges() || impactCounts().hasChanges(); }
    }

    public Result compare(ImportResult baseline, ImportResult candidate,
                          List<String> streets, Optional<String> borough) {
        if (!baseline.valid() || !candidate.valid()) {
            throw new IllegalArgumentException("Both imports must be valid before comparison.");
        }
        // Apply the existing filters to each side. Identity still uses the complete datasets:
        // entering/leaving a filter must not invent NEW/REMOVED for an ID present on both sides.
        List<ImportResult.JoinedImpact> beforeMatches = Report.matches(baseline, streets, borough);
        List<ImportResult.JoinedImpact> afterMatches = Report.matches(candidate, streets, borough);
        Map<String, List<Long>> beforeRefs = permitReferences(beforeMatches);
        Map<String, List<Long>> afterRefs = permitReferences(afterMatches);
        Set<String> relevantIds = new TreeSet<>(beforeRefs.keySet());
        relevantIds.addAll(afterRefs.keySet());
        List<PermitEntry> permits = new ArrayList<>();
        for (String id : relevantIds) {
            Permit before = baseline.permits().get(id);
            Permit after = candidate.permits().get(id);
            List<FieldChange> fields = before == null || after == null ? List.of() : changedFields(before, after);
            Kind kind;
            if (before == null) {
                kind = Kind.NEW;
            } else if (after == null) {
                kind = Kind.REMOVED;
            } else if (fields.isEmpty()) {
                kind = Kind.UNCHANGED;
            } else {
                kind = Kind.CHANGED;
            }
            permits.add(new PermitEntry(kind, id, fields,
                    beforeRefs.getOrDefault(id, List.of()), afterRefs.getOrDefault(id, List.of())));
        }

        Set<Long> beforeRecords = recordNumbers(beforeMatches);
        Set<Long> afterRecords = recordNumbers(afterMatches);
        Map<StreetImpact.ObservationKey, Deque<ImportResult.JoinedImpact>> remaining = new LinkedHashMap<>();
        for (ImportResult.JoinedImpact entry : baseline.joinedImpacts()) {
            remaining.computeIfAbsent(baseline.impactKey(entry.impact()), key -> new ArrayDeque<>()).addLast(entry);
        }
        List<ImpactEntry> impacts = new ArrayList<>();
        for (ImportResult.JoinedImpact after : candidate.joinedImpacts()) {
            StreetImpact.ObservationKey key = candidate.impactKey(after.impact());
            Deque<ImportResult.JoinedImpact> equalObservations = remaining.get(key);
            ImportResult.JoinedImpact before = equalObservations == null ? null : equalObservations.pollFirst();
            boolean beforeMatchesFilter = before != null && beforeRecords.contains(before.impact().sourceRecord());
            boolean afterMatchesFilter = afterRecords.contains(after.impact().sourceRecord());
            if (beforeMatchesFilter || afterMatchesFilter) {
                // All modeled descriptive fields are in the key. The only remaining field,
                // sourceRecord, is a location reference and explicitly excluded from differences.
                impacts.add(new ImpactEntry(before == null ? Kind.NEW : Kind.UNCHANGED, key,
                        Optional.ofNullable(before), Optional.of(after), beforeMatchesFilter, afterMatchesFilter));
            }
        }
        for (var group : remaining.entrySet()) {
            for (ImportResult.JoinedImpact before : group.getValue()) {
                if (beforeRecords.contains(before.impact().sourceRecord())) {
                    impacts.add(new ImpactEntry(Kind.REMOVED, group.getKey(), Optional.of(before),
                            Optional.empty(), true, false));
                }
            }
        }
        return new Result(permits, impacts);
    }

    private static Map<String, List<Long>> permitReferences(List<ImportResult.JoinedImpact> entries) {
        Map<String, List<Long>> references = new HashMap<>();
        for (var entry : entries) {
            references.computeIfAbsent(entry.permit().id(), id -> new ArrayList<>()).add(entry.impact().sourceRecord());
        }
        references.values().forEach(records -> records.sort(Long::compareTo));
        return references;
    }

    private static Set<Long> recordNumbers(List<ImportResult.JoinedImpact> entries) {
        Set<Long> records = new HashSet<>();
        entries.forEach(entry -> records.add(entry.impact().sourceRecord()));
        return records;
    }

    private static List<FieldChange> changedFields(Permit before, Permit after) {
        List<FieldChange> changes = new ArrayList<>();
        addDifference(changes, "borough", before.borough(), after.borough());
        addDifference(changes, "announced_start", before.startsAt(), after.startsAt());
        addDifference(changes, "announced_end", before.endsAt(), after.endsAt());
        addDifference(changes, "status", before.status(), after.status());
        addDifference(changes, "reason", before.reason(), after.reason());
        addDifference(changes, "source_load_date", before.sourceLoadDate().orElse(null), after.sourceLoadDate().orElse(null));
        return changes;
    }

    private static void addDifference(List<FieldChange> changes, String field, Object before, Object after) {
        if (!Objects.equals(before, after)) {
            changes.add(new FieldChange(field, before == null ? "not supplied" : before.toString(),
                    after == null ? "not supplied" : after.toString()));
        }
    }
}
