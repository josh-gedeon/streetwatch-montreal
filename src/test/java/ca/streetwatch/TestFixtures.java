package ca.streetwatch;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

final class TestFixtures {
    private TestFixtures() { }

    static Path fixture(String name) throws Exception {
        return Path.of(Objects.requireNonNull(TestFixtures.class.getResource("/synthetic/" + name)).toURI());
    }

    static ImportResult read(String permits, String impacts) throws Exception {
        return new CsvImporter().read(fixture(permits), fixture(impacts));
    }

    static ImportResult valid() throws Exception {
        return read("permits.csv", "impacts.csv");
    }

    static ImportResult comparisonBaseline() throws Exception {
        return read("comparison-baseline-permits.csv", "comparison-baseline-impacts.csv");
    }

    static ImportResult comparisonCandidate() throws Exception {
        return read("comparison-candidate-permits.csv", "comparison-candidate-impacts.csv");
    }

    static Path changeCell(Path directory, String fixtureName, long recordNumber,
                           String field, String replacement) throws Exception {
        Path edited = directory.resolve("edited-" + fixtureName);
        try (var reader = Files.newBufferedReader(fixture(fixtureName));
             var parser = CSVFormat.RFC4180.builder().setHeader().setSkipHeaderRecord(true).get().parse(reader);
             var writer = Files.newBufferedWriter(edited);
             var printer = new CSVPrinter(writer, CSVFormat.RFC4180)) {
            printer.printRecord(parser.getHeaderNames());
            int fieldIndex = parser.getHeaderNames().indexOf(field);
            if (fieldIndex < 0) throw new IllegalArgumentException("Unknown test field: " + field);
            for (var record : parser) {
                List<String> cells = new ArrayList<>();
                record.forEach(cells::add);
                if (record.getRecordNumber() == recordNumber) cells.set(fieldIndex, replacement);
                printer.printRecord(cells);
            }
        }
        return edited;
    }
}
