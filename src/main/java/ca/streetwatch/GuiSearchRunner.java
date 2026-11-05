package ca.streetwatch;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Read-only search adapter for a future GUI; no Swing components or separate processes. */
public final class GuiSearchRunner {
    public record Result(int exitCode, String report, String diagnostics) { }

    private final Clock clock;

    public GuiSearchRunner() {
        this(Clock.systemUTC());
    }

    // Tests use a fixed clock to compare the complete report with direct CLI execution.
    GuiSearchRunner(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Runs synchronously; a future Swing window must call this off its event thread.
     * Supply non-null paths, a list of non-null street terms, and non-null Optionals.
     * An empty street list is allowed for watchlist-only searches. Values are forwarded
     * unchanged so Main.run remains responsible for validation and matching rules.
     */
    public Result search(Path permits, Path impacts, List<String> streets,
                         Optional<String> borough, Optional<Path> watchlist) {
        Objects.requireNonNull(permits, "permits");
        Objects.requireNonNull(impacts, "impacts");
        Objects.requireNonNull(streets, "streets");
        Objects.requireNonNull(borough, "borough");
        Objects.requireNonNull(watchlist, "watchlist");

        List<String> arguments = new ArrayList<>();
        arguments.add("--permits");
        arguments.add(permits.toString());
        arguments.add("--impacts");
        arguments.add(impacts.toString());
        for (String street : streets) {
            arguments.add("--street");
            arguments.add(Objects.requireNonNull(street, "street term"));
        }
        if (borough.isPresent()) {
            arguments.add("--borough");
            arguments.add(borough.get());
        }
        if (watchlist.isPresent()) {
            arguments.add("--watchlist");
            arguments.add(watchlist.get().toString());
        }

        StringWriter report = new StringWriter();
        StringWriter diagnostics = new StringWriter();
        int exitCode;
        try (PrintWriter out = new PrintWriter(report);
             PrintWriter err = new PrintWriter(diagnostics)) {
            exitCode = Main.run(arguments.toArray(String[]::new), out, err, clock);
        }
        return new Result(exitCode, report.toString(), diagnostics.toString());
    }
}
