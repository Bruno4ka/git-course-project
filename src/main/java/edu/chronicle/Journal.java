package edu.chronicle;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Single-process UTF-8 journal. Timestamps and date queries use UTC. */
public final class Journal {
    private final Path file;
    private final Clock clock;
    private final long maxFileSize;

    public Journal(Path file, Clock clock) {
        this(file, clock, 1024 * 1024); // По умолчанию 1 МиБ
    }

    public Journal(Path file, Clock clock, long maxFileSize) {
        this.file = Objects.requireNonNull(file);
        this.clock = Objects.requireNonNull(clock);
        this.maxFileSize = maxFileSize;
    }

    public void add(String text) throws IOException {
        Objects.requireNonNull(text);
        if (text.isBlank() || text.contains("\n") || text.contains("\r")) {
            throw new IllegalArgumentException("Entry must be nonblank and fit on one line.");
        }

        String entry = "[" + clock.instant() + "] " + text + System.lineSeparator();
        byte[] bytes = entry.getBytes(StandardCharsets.UTF_8);

        if (Files.exists(file)) {
            long currentSize = Files.size(file);
            if (currentSize + bytes.length > maxFileSize) {
                Path archive = Path.of(file.toString() + ".1");
                Files.move(file, archive, StandardCopyOption.REPLACE_EXISTING);
            }
        }

        Files.write(file, bytes, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    public List<String> list() throws IOException {
        return list(Integer.MAX_VALUE);
    }

    public List<String> list(int limit) throws IOException {
        if (limit <= 0) {
            throw new IllegalArgumentException("Limit must be a positive integer.");
        }
        if (!Files.exists(file)) {
            return Collections.emptyList();
        }

        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);

        if (lines.size() <= limit) {
            return Collections.unmodifiableList(lines);
        }

        return Collections.unmodifiableList(lines.subList(lines.size() - limit, lines.size()));
    }

    public List<String> search(LocalDate date) throws IOException {
        if (!Files.exists(file)) {
            return Collections.emptyList();
        }

        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        List<String> result = new ArrayList<>();

        for (String line : lines) {
            if (!line.startsWith("[") || !line.contains("] ")) {
                throw new IOException("Malformed journal entry: " + line);
            }

            String datePart = line.substring(1, line.indexOf("] "));
            try {
                java.time.Instant.parse(datePart);
            } catch (java.time.format.DateTimeParseException e) {
                throw new IOException("Malformed journal entry (invalid date): " + line);
            }

            // Если дата валидна, проверяем совпадает ли она с искомой
            if (line.startsWith("[" + date.toString())) {
                result.add(line);
            }
        }
        return result;
    }
}