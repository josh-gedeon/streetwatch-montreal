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
                if (options.compare().isPresent() && samePath(destination, options.compare().get())) {
                    throw new IllegalArgumentException("--snapshot and --compare must not use the same path or file; the baseline is read-only.");
                }
                if (options.watchlist().isPresent() && samePath(destination, options.watchlist().get())) {
                    throw new IllegalArgumentException("--snapshot must not overwrite the watchlist, including a file alias.");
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

        Comparison.Result comparison = null;
        if (options.compare().isPresent()) {
            SnapshotLoader.Result baseline = new SnapshotLoader().load(options.compare().get());
            baseline.diagnostics().forEach(err::println);
            err.flush();
            if (!baseline.valid()) {
                err.println("Baseline rejected; no comparison or snapshot was written. Existing saved data is unchanged.");
                err.flush();
                return 3;
            }
            comparison = new Comparison().compare(baseline.data().orElseThrow(), result,
                    options.streets(), options.borough());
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
            out.println(comparison == null
                    ? "Validated baseline snapshot saved. Historical changes were not evaluated."
                    : "Validated candidate snapshot saved separately; comparison baseline was not modified.");
        }
        out.println("Input label: " + Report.display(options.label()));
        out.println("Imported at: " + importedAt);
        out.println("Retrieved at: " + options.retrievedAt().map(t -> t + " (user-supplied)").orElse("unknown"));
        if (comparison == null) {
            Report.write(result, options.streets(), options.borough(), out);
        } else {
            ComparisonReport.write(comparison, options.compare().orElseThrow(), options.streets(), options.borough(), out);
        }
        return 0;
    }

    private record Options(Path permits, Path impacts, List<String> streets, Optional<String> borough,
                           Optional<Path> watchlist, Optional<Path> snapshot, Optional<Path> compare,
                           Optional<Instant> retrievedAt, String label) { }

    private static Options parse(String[] args) throws IOException {
        Map<String, String> options = new HashMap<>();
        List<String> streets = new ArrayList<>();
        Set<String> allowed = Set.of("--permits", "--impacts", "--street", "--borough",
                "--watchlist", "--snapshot", "--compare", "--retrieved-at", "--label");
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
        if (!options.containsKey("--permits") || !options.containsKey("--impacts")
                || (streets.isEmpty() && !options.containsKey("--watchlist"))) {
            throw new IllegalArgumentException("--permits, --impacts and at least one --street or --watchlist are required.");
        }
        Optional<Path> watchlist = Optional.ofNullable(options.get("--watchlist")).map(Path::of);
        if (watchlist.isPresent()) {
            // Validate the whole file before any CSV import or snapshot write.
            // CLI terms stay in argument order; watchlist terms follow in file order.
            streets.addAll(new WatchlistReader().read(watchlist.get()));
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
                watchlist, Optional.ofNullable(options.get("--snapshot")).map(Path::of),
                Optional.ofNullable(options.get("--compare")).map(Path::of), retrieved,
                options.getOrDefault("--label", "local files; origin not independently verified"));
    }

    private static boolean samePath(Path a, Path b) throws IOException {
        return a.toAbsolutePath().normalize().equals(b.toAbsolutePath().normalize())
                || (Files.exists(a) && Files.exists(b) && Files.isSameFile(a, b));
    }

    private static void usage(PrintWriter out) {
        out.println("Usage: java -jar target/streetwatch.jar --permits FILE --impacts FILE");
        out.println("       (--street TEXT and/or --watchlist FILE) [--street TEXT ...]");
        out.println("       [--borough NAME] [--snapshot FILE.zip]");
        out.println("       [--compare FILE.zip] (read-only StreetWatch baseline; must differ from --snapshot)");
        out.println("       [--retrieved-at OFFSET_DATE_TIME] [--label TEXT]");
        out.println("Street: case/accent-insensitive substring of affected street name; all effective terms use OR.");
        out.println("Watchlist: one UTF-8 street search per line; at most 64 KiB; one --watchlist per command.");
        out.println("Blank lines and lines starting with # after whitespace are ignored; inline # is literal.");
        out.println("The watchlist is read only when this command runs; it does not start background monitoring.");
        out.println("Borough: case/accent-insensitive exact name. Input IDs are never normalized.");
        out.println("No network requests. Retrieval time is unknown unless explicitly supplied.");
        out.println("Exit codes: 0 success (including differences); 2 command/watchlist error; 3 rejected import/invalid baseline; 4 snapshot save failure.");
        out.flush();
    }
}
