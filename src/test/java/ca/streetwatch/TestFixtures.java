package ca.streetwatch;

import java.nio.file.Path;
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
}
