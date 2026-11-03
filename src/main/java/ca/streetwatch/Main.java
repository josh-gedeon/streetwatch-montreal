package ca.streetwatch;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class Main {
    private Main() { }

    public static void main(String[] args) {
        int code = run(args, new PrintWriter(System.out, true, StandardCharsets.UTF_8),
                new PrintWriter(System.err, true, StandardCharsets.UTF_8), Clock.systemUTC());
        System.exit(code);
    }

    // Kept separate from System.exit so JUnit can test real CLI behaviour offline.
    static int run(String[] args, PrintWriter out, PrintWriter err, Clock clock) {
        if (args.length == 1 && args[0].equals("--help")) {
            usage(out);
            return 0;
        }
        final Options options;
        try {
            options = parse(args);
            if (options.snapshot().isPresent()) {
                Path destination = options.snapshot().get();
                if (samePath(destination, options.permits()) || samePath(destination, options.impacts())) {
                    throw new IllegalArgumentException("--snapshot must not overwrite either input CSV.");
                }
            }
        } catch (IllegalArgumentException | DateTimeParseException | IOException ex) {
            err.println("Invalid command: " + ex.getMessage());
            usage(err);
            return 2;
        }

        ImportResult result = new CsvImporter().read(options.permits(), options.impacts());
        result.diagnostics().forEach(err::println);
        err.flush();
        if (!result.valid()) {
            err.println("Import rejected; no snapshot was written. Existing saved data is unchanged.");
            err.flush();
            return 3;
        }

        Instant importedAt = clock.instant();
        if (options.snapshot().isPresent()) {
            try {
                new SnapshotStore().save(result, options.snapshot().get(), importedAt,
                        options.retrievedAt(), options.label());
            } catch (IOException ex) {
                err.println("Snapshot save failed; previous saved data was not replaced: " + ex.getMessage());
                err.flush();
                return 4;
            }
            out.println("Validated baseline snapshot saved. Historical changes were not evaluated.");
        }
        out.println("Input label: " + Report.display(options.label()));
        out.println("Imported at: " + importedAt);
        out.println("Retrieved at: " + options.retrievedAt().map(t -> t + " (user-supplied)").orElse("unknown"));
        Report.write(result, options.streets(), options.borough(), out);
        return 0;
    }

    private record Options(Path permits, Path impacts, List<String> streets, Optional<String> borough,
                           Optional<Path> snapshot, Optional<Instant> retrievedAt, String label) { }

    private static Options parse(String[] args) {
        Map<String, String> options = new HashMap<>();
        List<String> streets = new ArrayList<>();
        Set<String> allowed = Set.of("--permits", "--impacts", "--street", "--borough",
                "--snapshot", "--retrieved-at", "--label");
        for (int i = 0; i < args.length; i += 2) {
            String name = args[i];
            if (!allowed.contains(name)) {
                throw new IllegalArgumentException("Unknown option: " + name);
            }
            if (i + 1 >= args.length || args[i + 1].startsWith("--") || args[i + 1].isBlank()) {
                throw new IllegalArgumentException("Missing or blank value for " + name);
            }
            if (name.equals("--street")) {
                streets.add(args[i + 1]);
            } else if (options.putIfAbsent(name, args[i + 1]) != null) {
                throw new IllegalArgumentException("Duplicate option: " + name);
            }
        }
        if (!options.containsKey("--permits") || !options.containsKey("--impacts") || streets.isEmpty()) {
            throw new IllegalArgumentException("--permits, --impacts and at least one --street are required.");
        }
        // Validate normalized filters before a possible snapshot write.
        if (streets.stream().map(Report::normalize).anyMatch(String::isBlank)
                || Optional.ofNullable(options.get("--borough")).map(Report::normalize)
                .filter(String::isBlank).isPresent()) {
            throw new IllegalArgumentException("Filters must contain searchable characters.");
        }
        Optional<Instant> retrieved = Optional.ofNullable(options.get("--retrieved-at"))
                .map(s -> OffsetDateTime.parse(s).toInstant());
        return new Options(Path.of(options.get("--permits")), Path.of(options.get("--impacts")),
                List.copyOf(streets), Optional.ofNullable(options.get("--borough")),
                Optional.ofNullable(options.get("--snapshot")).map(Path::of), retrieved,
                options.getOrDefault("--label", "local files; origin not independently verified"));
    }

    private static boolean samePath(Path a, Path b) throws IOException {
        return a.toAbsolutePath().normalize().equals(b.toAbsolutePath().normalize())
                || (Files.exists(a) && Files.exists(b) && Files.isSameFile(a, b));
    }

    private static void usage(PrintWriter out) {
        out.println("Usage: java -jar target/streetwatch.jar --permits FILE --impacts FILE --street TEXT");
        out.println("       [--street TEXT ...] [--borough NAME] [--snapshot FILE.zip]");
        out.println("       [--retrieved-at OFFSET_DATE_TIME] [--label TEXT]");
        out.println("Street: case/accent-insensitive substring of affected street name; repeated values use OR.");
        out.println("Borough: case/accent-insensitive exact name. Input IDs are never normalized.");
        out.println("No network requests. Retrieval time is unknown unless explicitly supplied.");
        out.println("Exit codes: 0 success; 2 command error; 3 rejected import; 4 snapshot save failure.");
        out.flush();
    }
}
