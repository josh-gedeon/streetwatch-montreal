package ca.streetwatch;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** One complete baseline ZIP, committed by an atomic same-directory replacement. */
public final class SnapshotStore {
    static final String FORMAT = "streetwatch-baseline-v1";
    public static final String DATASET_URL = "https://donnees.montreal.ca/dataset/info-travaux";
    public static final String LICENSE_URL = "https://creativecommons.org/licenses/by/4.0/";
    public static final String PERMITS_URL = "https://donnees.montreal.ca/dataset/667342f7-f667-4c3c-9837-65e81312cd8d/resource/cc41b532-f12d-40fb-9f55-eb58c9a2b12b/download/entraves-travaux-en-cours.csv";
    public static final String IMPACTS_URL = "https://donnees.montreal.ca/dataset/667342f7-f667-4c3c-9837-65e81312cd8d/resource/a2bc8014-488c-495d-941b-e7ae1999d1bd/download/impacts-entraves-travaux-en-cours.csv";

    @FunctionalInterface
    interface AtomicPromoter {
        void promote(Path candidate, Path destination) throws IOException;
    }

    private final AtomicPromoter promoter;

    public SnapshotStore() {
        this((candidate, destination) -> Files.move(candidate, destination,
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING));
    }

    // A small fault-injection seam lets tests simulate promotion failure without permission tricks.
    SnapshotStore(AtomicPromoter promoter) {
        this.promoter = promoter;
    }

    public void save(ImportResult result, Path destination, Instant importedAt,
                     Optional<Instant> retrievedAt, String label) throws IOException {
        if (!result.valid()) {
            throw new IllegalArgumentException("Cannot save a rejected import.");
        }
        byte[] permits = result.permitsCsv();
        byte[] impacts = result.impactsCsv();
        Properties metadata = new Properties();
        metadata.setProperty("format", FORMAT);
        metadata.setProperty("input_label", label);
        metadata.setProperty("input_origin", "local-files");
        metadata.setProperty("imported_at", importedAt.toString());
        metadata.setProperty("retrieved_at", retrievedAt.map(Instant::toString).orElse("unknown"));
        metadata.setProperty("retrieved_at_provenance", retrievedAt.isPresent() ? "user-supplied" : "unknown");
        metadata.setProperty("historical_changes", "not_evaluated");
        metadata.setProperty("reference_dataset.url", DATASET_URL);
        metadata.setProperty("reference_dataset.permits_url", PERMITS_URL);
        metadata.setProperty("reference_dataset.impacts_url", IMPACTS_URL);
        metadata.setProperty("reference_dataset.credit", "Ville de Montréal; CC BY 4.0; no endorsement implied");
        metadata.setProperty("reference_dataset.license", LICENSE_URL);
        metadata.setProperty("permits.sha256", sha256(permits));
        metadata.setProperty("impacts.sha256", sha256(impacts));
        metadata.setProperty("permits.count", Integer.toString(result.permits().size()));
        metadata.setProperty("impacts.count", Integer.toString(result.impacts().size()));
        // Source load_date values remain in the unchanged CSV. They are never retrieval timestamps.
        ByteArrayOutputStream metadataBytes = new ByteArrayOutputStream();
        metadata.store(metadataBytes, "StreetWatch milestone 1; original CSV bytes retained");

        Path target = destination.toAbsolutePath().normalize();
        Files.createDirectories(target.getParent());
        Path candidate = Files.createTempFile(target.getParent(), ".streetwatch-", ".zip");
        try {
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(candidate))) {
                writeEntry(zip, "permits.csv", permits);
                writeEntry(zip, "impacts.csv", impacts);
                writeEntry(zip, "metadata.properties", metadataBytes.toByteArray());
            }
            verifyCandidate(candidate, permits, impacts, metadata);
            // No non-atomic fallback: an unsupported filesystem must fail without replacing target.
            promoter.promote(candidate, target);
        } finally {
            try {
                Files.deleteIfExists(candidate);
            } catch (IOException ignored) {
                // Cleanup must not mask a promotion failure or misreport a successful commit.
                // A leftover .streetwatch-*.zip is never read as the saved baseline.
            }
        }
    }

    private static void writeEntry(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    private static void verifyCandidate(Path candidate, byte[] permits, byte[] impacts,
                                         Properties expectedMetadata) throws IOException {
        try (ZipFile zip = new ZipFile(candidate.toFile())) {
            if (zip.size() != 3
                    || !Arrays.equals(permits, entryBytes(zip, "permits.csv"))
                    || !Arrays.equals(impacts, entryBytes(zip, "impacts.csv"))) {
                throw new IOException("Candidate snapshot differs from the completely validated CSV pair.");
            }
            Properties saved = new Properties();
            saved.load(new ByteArrayInputStream(entryBytes(zip, "metadata.properties")));
            if (!expectedMetadata.equals(saved)) {
                throw new IOException("Candidate snapshot metadata failed verification.");
            }
        }
    }

    private static byte[] entryBytes(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) {
            throw new IOException("Candidate snapshot is missing " + name);
        }
        try (var input = zip.getInputStream(entry)) {
            return input.readAllBytes();
        }
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("The JDK must provide SHA-256.", impossible);
        }
    }
}
