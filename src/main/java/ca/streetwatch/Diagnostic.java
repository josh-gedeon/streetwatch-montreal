package ca.streetwatch;

/** Record numbers exclude the header; zero denotes a file/header-level problem. */
public record Diagnostic(Severity severity, String source, long record,
                         String code, String message) {
    public enum Severity { WARNING, ERROR }

    @Override
    public String toString() {
        String location = record == 0 ? source : source + " record " + record;
        // Avoid untrusted CSV values inserting terminal control sequences or log lines.
        String safe = message.replaceAll("[\\p{Cntrl}]", " ");
        return severity + " " + code + " [" + location + "]: " + safe;
    }
}
