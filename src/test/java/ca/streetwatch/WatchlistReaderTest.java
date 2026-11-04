package ca.streetwatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class WatchlistReaderTest {
    @TempDir Path temporary;
    private final WatchlistReader reader = new WatchlistReader();

    @Test
    void readsAccentsAndPreservesInteriorTextAndDuplicateTerms() throws Exception {
        Path file = write("  Sainte-Catherine  \nrue de l'Église\n  Rue  des\tÉrables  \nSainte-Catherine\n");
        byte[] before = Files.readAllBytes(file);
        assertEquals(List.of("Sainte-Catherine", "rue de l'Église", "Rue  des\tÉrables", "Sainte-Catherine"), reader.read(file));
        assertArrayEquals(before, Files.readAllBytes(file));
    }

    @Test
    void ignoresBlankAndCommentLinesIncludingSurroundingUnicodeWhitespace() throws Exception {
        Path file = write("\n \t\n # Comment\n\t# Another\n\u00a0# Comment after nonbreaking space\n"
                + "\u2003Sainte-Catherine\u202f\n\u00a0\n");
        assertEquals(List.of("Sainte-Catherine"), reader.read(file));
    }

    @Test
    void treatsInlineHashAsLiteralText() throws Exception {
        Path file = write("rue de l'Église # east\nRue#2\n");
        assertEquals(List.of("rue de l'Église # east", "Rue#2"), reader.read(file));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\n", "\r\n", "\r"})
    void acceptsCommonLineEndingsAndNoFinalNewline(String ending) throws Exception {
        Path file = write("# Comment" + ending + "Sainte-Catherine" + ending + "rue de l'Église");
        assertEquals(List.of("Sainte-Catherine", "rue de l'Église"), reader.read(file));
    }

    @Test
    void acceptsOneLeadingUtf8BomWithoutChangingTheFile() throws Exception {
        Path file = write("\uFEFF# Comment\nrue de l'Église\n");
        byte[] before = Files.readAllBytes(file);
        assertEquals(List.of("rue de l'Église"), reader.read(file));
        assertArrayEquals(before, Files.readAllBytes(file));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " \t\r\n\u00a0", "# Only comments\n  # Still comments\n", "\uFEFF"})
    void rejectsAFileWithoutTerms(String text) throws Exception {
        Path file = write(text);
        IOException error = assertThrows(IOException.class, () -> reader.read(file));
        assertTrue(error.getMessage().contains(file.toString()));
        assertTrue(error.getMessage().contains("at least one searchable street term"));
    }

    @Test
    void rejectsTheWholeFileWhenOneTermNormalizesToEmptyAndIdentifiesItsLine() throws Exception {
        Path file = write("# Comment\nSainte-Catherine\n\u0301\nrue de l'Église\n");
        IOException error = assertThrows(IOException.class, () -> reader.read(file));
        assertTrue(error.getMessage().contains(file.toString()));
        assertTrue(error.getMessage().contains("line 3"));
        assertTrue(error.getMessage().contains("no searchable characters after normalization"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"rue\u0000test", "rue\u001B[2J", "rue\u007Ftest"})
    void rejectsControlCharactersInATermWithALineReference(String term) throws Exception {
        Path file = write("# Comment\n" + term + "\n");
        IOException error = assertThrows(IOException.class, () -> reader.read(file));
        assertTrue(error.getMessage().contains("line 2"));
        assertTrue(error.getMessage().contains("control character U+"));
    }

    @Test
    void rejectsMissingFilesAndDirectoriesWithAFileReference() {
        Path missing = temporary.resolve("missing.txt");
        IOException missingError = assertThrows(IOException.class, () -> reader.read(missing));
        assertTrue(missingError.getMessage().contains(missing.toString()));
        IOException directoryError = assertThrows(IOException.class, () -> reader.read(temporary));
        assertTrue(directoryError.getMessage().contains(temporary.toString()));
        assertTrue(directoryError.getMessage().contains("regular file"));
    }

    @Test
    void rejectsAnUnreadableFileWhenHostPermissionsCanEnforceIt() throws Exception {
        Path file = write("Sainte-Catherine\n");
        assumeTrue(Files.getFileStore(file).supportsFileAttributeView("posix"),
                "This host does not support POSIX file permissions.");
        Set<PosixFilePermission> original = Files.getPosixFilePermissions(file);
        try {
            Files.setPosixFilePermissions(file, Set.of());
            assumeFalse(Files.isReadable(file),
                    "This user can read a mode-000 file (for example, a privileged user); unreadability cannot be exercised.");
            IOException error = assertThrows(IOException.class, () -> reader.read(file));
            assertTrue(error.getMessage().contains(file.toString()));
            assertTrue(error.getMessage().contains("cannot read"));
        } finally {
            Files.setPosixFilePermissions(file, original);
        }
    }

    @Test
    void rejectsInvalidUtf8EvenOnAnOtherwiseIgnoredCommentLine() throws Exception {
        Path file = temporary.resolve("invalid.txt");
        Files.write(file, new byte[]{'#', ' ', (byte) 0xff, '\n'});
        IOException error = assertThrows(IOException.class, () -> reader.read(file));
        assertTrue(error.getMessage().contains(file.toString()));
        assertTrue(error.getMessage().contains("invalid UTF-8"));
    }

    @Test
    void acceptsExactly64KiBAndRejectsTheNextByte() throws Exception {
        // The limit is bytes, not Java character count: each é uses two UTF-8 bytes.
        String term = "é".repeat(WatchlistReader.MAX_BYTES / 2);
        Path file = write(term);
        assertEquals(65536, Files.size(file));
        assertEquals(List.of(term), reader.read(file));
        Files.writeString(file, term + "\n", StandardCharsets.UTF_8);
        IOException error = assertThrows(IOException.class, () -> reader.read(file));
        assertTrue(error.getMessage().contains(file.toString()));
        assertTrue(error.getMessage().contains("64 KiB (65536 byte) limit"));
    }

    @Test
    void readsNonCommentLinesAsSearchTextAndNotAsOptions() throws Exception {
        Path file = write("--borough Verdun\nSainte-Catherine\n");
        assertEquals(List.of("--borough Verdun", "Sainte-Catherine"), reader.read(file));
    }

    private Path write(String text) throws IOException {
        Path file = temporary.resolve("watchlist.txt");
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return file;
    }
}
