package ca.streetwatch;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.csv.DuplicateHeaderMode;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Local-file parsing and joining only. No network access or persistent writes. */
public final class CsvImporter {
    static final int MAX_CSV_BYTES = 20 * 1024 * 1024;
    private static final Set<String> PERMIT_HEADERS = Set.of(
            "id", "permit_permit_id", "boroughid", "duration_start_date", "duration_end_date");
    private static final Set<String> IMPACT_HEADERS = Set.of("id_request", "streetid", "name");
    private static final CSVFormat FORMAT = CSVFormat.RFC4180.builder()
            .setHeader().setSkipHeaderRecord(true)
            .setAllowMissingColumnNames(false)
            .setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW)
            .setIgnoreEmptyLines(false).setLenientEof(false).setTrailingData(false).get();

    public ImportResult read(Path permitsPath, Path impactsPath) {
        List<Diagnostic> diagnostics = new ArrayList<>();
        byte[] permitsBytes = readBytes(permitsPath, "permits", diagnostics);
        byte[] impactsBytes = readBytes(impactsPath, "impacts", diagnostics);
        return parse(permitsBytes, impactsBytes, diagnostics);
    }

    // Baseline archives use the same parser and validation, without extracting files to disk.
    ImportResult read(byte[] permitsBytes, byte[] impactsBytes) {
        List<Diagnostic> diagnostics = new ArrayList<>();
        if (permitsBytes.length > MAX_CSV_BYTES) {
            error(diagnostics, "permits", 0, "FILE_TOO_LARGE", "Maximum supported size is 20 MiB.");
            permitsBytes = null;
        }
        if (impactsBytes.length > MAX_CSV_BYTES) {
            error(diagnostics, "impacts", 0, "FILE_TOO_LARGE", "Maximum supported size is 20 MiB.");
            impactsBytes = null;
        }
        return parse(permitsBytes, impactsBytes, diagnostics);
    }

    private byte[] readBytes(Path path, String source, List<Diagnostic> diagnostics) {
        try (InputStream input = Files.newInputStream(path)) {
            byte[] bytes = input.readNBytes(MAX_CSV_BYTES + 1);
            if (bytes.length > MAX_CSV_BYTES) {
                error(diagnostics, source, 0, "FILE_TOO_LARGE", "Maximum supported size is 20 MiB.");
                return null;
            }
            return bytes;
        } catch (IOException ex) {
            error(diagnostics, source, 0, "READ_FAILED", ex.getMessage());
            return null;
        }
    }

    private ImportResult parse(byte[] permitsBytes, byte[] impactsBytes, List<Diagnostic> diagnostics) {
        Map<String, Permit> permits = new LinkedHashMap<>();
        List<StreetImpact> impacts = new ArrayList<>();
        Map<String, List<String>> permitRows = new HashMap<>();
        Map<String, String> numbersToIds = new HashMap<>();
        Set<List<String>> impactRows = new HashSet<>();
        Map<Long, StreetImpact.ObservationKey> impactKeys = new HashMap<>();

        readRows(permitsBytes, "permits", PERMIT_HEADERS, diagnostics, record -> {
            List<String> cells = cells(record);
            String id = required(record, "id", "permits", diagnostics);
            String number = required(record, "permit_permit_id", "permits", diagnostics);
            String borough = required(record, "boroughid", "permits", diagnostics);
            Instant start = requiredDate(record, "duration_start_date", diagnostics);
            Instant end = requiredDate(record, "duration_end_date", diagnostics);
            String loadValue = optional(record, "load_date");
            Instant load = loadValue.isBlank() ? null : date(loadValue, "load_date", record, diagnostics);
            boolean badLoad = !loadValue.isBlank() && load == null;
            if (start != null && end != null && end.isBefore(start)) {
                error(diagnostics, "permits", record.getRecordNumber(), "INVALID_INTERVAL",
                        "duration_end_date precedes duration_start_date.");
                return;
            }
            if (id == null || number == null || borough == null || start == null || end == null || badLoad) {
                return;
            }
            List<String> previous = permitRows.putIfAbsent(id, cells);
            if (previous != null) {
                if (previous.equals(cells)) {
                    warning(diagnostics, "permits", record.getRecordNumber(), "DUPLICATE_PERMIT",
                            "Identical parsed row for id '" + id + "'; retaining one permit.");
                } else {
                    error(diagnostics, "permits", record.getRecordNumber(), "CONFLICTING_PERMIT",
                            "Different rows use the same id '" + id + "'; no row is chosen as authoritative.");
                }
                return;
            }
            String otherId = numbersToIds.putIfAbsent(number, id);
            if (otherId != null && !otherId.equals(id)) {
                warning(diagnostics, "permits", record.getRecordNumber(), "REUSED_PERMIT_NUMBER",
                        "Permit number '" + number + "' belongs to multiple request IDs; join still uses id.");
            }
            permits.put(id, new Permit(id, number, borough.strip(), start, end, Optional.ofNullable(load),
                    optional(record, "currentstatus"), optional(record, "reason_category")));
        });

        readRows(impactsBytes, "impacts", IMPACT_HEADERS, diagnostics, record -> {
            String permitId = required(record, "id_request", "impacts", diagnostics);
            String streetId = required(record, "streetid", "impacts", diagnostics);
            String name = required(record, "name", "impacts", diagnostics);
            if (permitId == null || streetId == null || name == null) {
                return;
            }
            if (!impactRows.add(cells(record))) {
                warning(diagnostics, "impacts", record.getRecordNumber(), "DUPLICATE_IMPACT",
                        "Identical parsed impact row; preserved because the source supplies no unique impact ID.");
            }
            impacts.add(new StreetImpact(permitId, streetId, name.strip(),
                    optional(record, "fromname"), optional(record, "toname"),
                    optional(record, "streetimpacttype"), optional(record, "sidewalk_blockedtype"),
                    optional(record, "bikepath_blockedtype"), record.getRecordNumber()));
            // Keep exact identity cells separately so milestone-1 display models stay unchanged.
            impactKeys.put(record.getRecordNumber(), new StreetImpact.ObservationKey(
                    permitId, streetId, name, rawOptional(record, "fromname"), rawOptional(record, "toname"),
                    rawOptional(record, "streetimpacttype"), rawOptional(record, "sidewalk_blockedtype"),
                    rawOptional(record, "bikepath_blockedtype")));
        });

        List<ImportResult.JoinedImpact> joined = new ArrayList<>();
        for (StreetImpact impact : impacts) {
            Permit permit = permits.get(impact.permitId());
            if (permit == null) {
                error(diagnostics, "impacts", impact.sourceRecord(), "UNMATCHED_REFERENCE",
                        "id_request '" + impact.permitId() + "' has no valid matching permits.id.");
            } else {
                joined.add(new ImportResult.JoinedImpact(permit, impact));
            }
        }
        return new ImportResult(permits, impacts, joined, diagnostics,
                permitsBytes == null ? new byte[0] : permitsBytes,
                impactsBytes == null ? new byte[0] : impactsBytes, impactKeys);
    }

    private interface RowConsumer { void accept(CSVRecord record); }

    private void readRows(byte[] bytes, String source, Set<String> requiredHeaders,
                          List<Diagnostic> diagnostics, RowConsumer consumer) {
        if (bytes == null) {
            return; // The read error is already recorded.
        }
        final String text;
        try {
            String decoded = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
            text = decoded.startsWith("\uFEFF") ? decoded.substring(1) : decoded;
        } catch (CharacterCodingException ex) {
            error(diagnostics, source, 0, "INVALID_UTF8", "Input is not valid UTF-8; no replacement characters inserted.");
            return;
        }

        long count = 0;
        try (CSVParser parser = FORMAT.parse(new StringReader(text))) {
            Set<String> present = parser.getHeaderMap().keySet();
            List<String> missing = requiredHeaders.stream().filter(h -> !present.contains(h)).sorted().toList();
            if (!missing.isEmpty()) {
                error(diagnostics, source, 0, "MISSING_HEADERS", "Required headers missing: " + String.join(", ", missing));
                return;
            }
            for (CSVRecord record : parser) {
                count++;
                if (!record.isConsistent()) {
                    error(diagnostics, source, record.getRecordNumber(), "COLUMN_COUNT",
                            "Expected " + parser.getHeaderNames().size() + " fields but found " + record.size() + ".");
                    continue;
                }
                consumer.accept(record);
            }
            if (count == 0) {
                error(diagnostics, source, 0, "EMPTY_DATA", "Header-only input is rejected; review the source before replacing a baseline.");
            }
        } catch (UncheckedIOException | IOException ex) {
            error(diagnostics, source, count + 1, "MALFORMED_CSV", ex.getMessage());
        } catch (IllegalStateException ex) {
            // The iterator contract also permits an IOException wrapped this way.
            if (ex.getCause() instanceof IOException) {
                error(diagnostics, source, count + 1, "MALFORMED_CSV", ex.getCause().getMessage());
            } else {
                throw ex;
            }
        } catch (IllegalArgumentException ex) {
            error(diagnostics, source, 0, "INVALID_HEADER", ex.getMessage());
        }
    }

    private static List<String> cells(CSVRecord record) {
        List<String> cells = new ArrayList<>(record.size());
        record.forEach(cells::add);
        return List.copyOf(cells);
    }

    private static String required(CSVRecord record, String field, String source, List<Diagnostic> diagnostics) {
        String value = record.get(field);
        if (value.isBlank()) {
            error(diagnostics, source, record.getRecordNumber(), "REQUIRED_VALUE", field + " must not be blank.");
            return null;
        }
        return value; // Preserve source identifiers exactly, including case and whitespace.
    }

    private static String optional(CSVRecord record, String field) {
        return rawOptional(record, field).strip();
    }

    private static String rawOptional(CSVRecord record, String field) {
        return record.isMapped(field) ? record.get(field) : "";
    }

    private static Instant requiredDate(CSVRecord record, String field, List<Diagnostic> diagnostics) {
        String value = required(record, field, "permits", diagnostics);
        return value == null ? null : date(value, field, record, diagnostics);
    }

    private static Instant date(String value, String field, CSVRecord record, List<Diagnostic> diagnostics) {
        try {
            return OffsetDateTime.parse(value.strip()).toInstant();
        } catch (DateTimeParseException ex) {
            error(diagnostics, "permits", record.getRecordNumber(), "INVALID_DATE",
                    field + " must be an ISO-8601 date-time with an offset, e.g. 2026-11-02T14:00:00Z.");
            return null;
        }
    }

    private static void error(List<Diagnostic> diagnostics, String source, long record, String code, String message) {
        diagnostics.add(new Diagnostic(Diagnostic.Severity.ERROR, source, record, code, String.valueOf(message)));
    }

    private static void warning(List<Diagnostic> diagnostics, String source, long record, String code, String message) {
        diagnostics.add(new Diagnostic(Diagnostic.Severity.WARNING, source, record, code, message));
    }
}
