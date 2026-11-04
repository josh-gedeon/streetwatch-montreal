package ca.streetwatch;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Reads literal street searches. It never writes files or interprets commands/options. */
public final class WatchlistReader {
    static final int MAX_BYTES = 64 * 1024;

    public List<String> read(Path path) throws IOException {
        if (!Files.isRegularFile(path)) {
            throw problem(path, 0, "cannot read a regular file at this path.");
        }
        final byte[] bytes;
        try (var input = Files.newInputStream(path)) {
            bytes = input.readNBytes(MAX_BYTES + 1);
        } catch (IOException ex) {
            throw new IOException("Watchlist " + Report.quote(path.toString())
                    + ": cannot read file: " + ex.getMessage(), ex);
        }
        if (bytes.length > MAX_BYTES) {
            throw problem(path, 0, "exceeds the 64 KiB (65536 byte) limit.");
        }

        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException ex) {
            throw problem(path, 0, "invalid UTF-8; save the file as UTF-8 plain text.");
        }
        // A leading UTF-8 BOM is an encoding signature, not part of the first street name.
        if (text.startsWith("\uFEFF")) text = text.substring(1);

        List<String> terms = new ArrayList<>();
        String[] lines = text.split("\r\n|\r|\n", -1);
        for (int index = 0; index < lines.length; index++) {
            String term = trimWhitespace(lines[index]);
            if (term.isEmpty() || term.startsWith("#")) continue;

            for (int character = 0; character < term.length(); character++) {
                char value = term.charAt(character);
                if (Character.isISOControl(value) && value != '\t') {
                    throw problem(path, index + 1, String.format(
                            "street term contains control character U+%04X.", (int) value));
                }
            }
            if (Report.normalize(term).isBlank()) {
                throw problem(path, index + 1, "street term has no searchable characters after normalization.");
            }
            terms.add(term); // Preserve spelling, interior whitespace, inline # and duplicate terms.
        }
        if (terms.isEmpty()) {
            throw problem(path, 0, "must contain at least one searchable street term.");
        }
        return List.copyOf(terms);
    }

    private static String trimWhitespace(String line) {
        int start = 0;
        int end = line.length();
        while (start < end && isWhitespace(line.charAt(start))) start++;
        while (end > start && isWhitespace(line.charAt(end - 1))) end--;
        return line.substring(start, end);
    }

    private static boolean isWhitespace(char character) {
        return Character.isWhitespace(character) || Character.isSpaceChar(character);
    }

    private static IOException problem(Path path, int line, String message) {
        String location = "Watchlist " + Report.quote(path.toString());
        if (line > 0) location += " line " + line;
        return new IOException(location + ": " + message);
    }
}
