package io.github.connor2110.pipepractice.api.name;

import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads the tune-name catalogue from a file kept outside the repository (the names stay private:
 * Connor, 5 Dec 2026). When the API starts with {@code birl.tune-names.file} set (in Compose,
 * {@code BIRL_TUNE_NAMES_FILE}), it adds every name in that file it doesn't already have, and
 * removes names imported before that the file no longer has. Names an admin added on the review
 * panel are kept. Starting again with the same file changes nothing.
 *
 * <p>The file is CSV, UTF-8, with a header row {@code name,type}; a name with a comma is quoted.
 * The type is one of {@link TuneType}'s names, such as {@code MARCH_2_4}. A row with a blank name, a
 * name over 200 characters or a type Birl doesn't have is skipped and counted.
 */
@Component
// Set and not blank: the server's compose file passes it through empty when there's no file.
@ConditionalOnExpression("!'${birl.tune-names.file:}'.isBlank()")
class TuneNameImport implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(TuneNameImport.class);
    /** The longest name the {@code tune_name} table holds. */
    static final int MAX_NAME = 200;

    /** What a file held: the names to add, and how many rows were skipped. */
    record Read(List<TuneNames.Suggestion> names, int skipped) {
    }

    private final JdbcTemplate jdbc;
    private final Path file;
    private final UnlistedTuneNames reviewed;

    TuneNameImport(JdbcTemplate jdbc, @Value("${birl.tune-names.file}") String file, UnlistedTuneNames reviewed) {
        this.jdbc = jdbc;
        this.file = Path.of(file);
        this.reviewed = reviewed;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws IOException {
        Read read = read(Files.readString(file, StandardCharsets.UTF_8));
        // A type an admin set on the review instead of the catalogue's wins over the file (Connor,
        // 11 Dec 2026): the file's other types for that name aren't loaded.
        Map<String, TuneType> wins = reviewed.reviewedTypesThatWin();
        int added = 0;
        int overridden = 0;
        for (TuneNames.Suggestion name : read.names()) {
            TuneType winner = wins.get(UnlistedTuneNames.withoutThe(UnlistedTuneNames.key(name.name())));
            if (winner != null && winner != name.type()) {
                overridden++;
                continue;
            }
            added += jdbc.update("INSERT INTO tune_name (name, type) VALUES (?, ?) ON CONFLICT (name, type) DO NOTHING",
                    name.name(), name.type().name());
        }
        // The file is the list: names imported before that it no longer has (a corrected spelling,
        // say) go. Names an admin added on the review panel stay. A file with no names takes
        // nothing away, so a broken file can't empty the catalogue.
        int removed = 0;
        if (!read.names().isEmpty()) {
            Set<String> inFile = read.names().stream().map(name -> name.name() + "\n" + name.type()).collect(Collectors.toSet());
            List<Long> gone = jdbc.query("SELECT id, name, type FROM tune_name WHERE NOT from_review", (row, i) ->
                    inFile.contains(row.getString("name") + "\n" + row.getString("type")) ? null : row.getLong("id"))
                    .stream().filter(Objects::nonNull).toList();
            for (Long id : gone) {
                removed += jdbc.update("DELETE FROM tune_name WHERE id = ?", id);
            }
        }
        LOG.info("Tune names from {}: {} read, {} added, {} already there, {} no longer in it removed, {} rows skipped, "
                + "{} left out as the review set another type", file, read.names().size(), added,
                read.names().size() - added - overridden, removed, read.skipped(), overridden);
    }

    /** The names in a CSV text with a {@code name,type} header. */
    static Read read(String csv) {
        List<List<String>> rows = rows(csv.startsWith("﻿") ? csv.substring(1) : csv);
        if (rows.isEmpty() || !rows.getFirst().stream().map(cell -> cell.strip().toLowerCase(Locale.ROOT)).toList()
                .equals(List.of("name", "type"))) {
            throw new IllegalArgumentException("A tune-name file starts with the header row: name,type");
        }
        List<TuneNames.Suggestion> names = new ArrayList<>();
        int skipped = 0;
        for (List<String> row : rows.subList(1, rows.size())) {
            if (row.size() == 1 && row.getFirst().isBlank()) {
                continue;
            }
            String name = row.isEmpty() ? "" : row.get(0).strip();
            TuneType type = row.size() < 2 ? null : type(row.get(1).strip());
            if (row.size() != 2 || name.isEmpty() || name.length() > MAX_NAME || type == null) {
                skipped++;
            } else {
                names.add(new TuneNames.Suggestion(name, type));
            }
        }
        return new Read(names, skipped);
    }

    private static TuneType type(String name) {
        // The file's "JIG", from before jigs were split by time signature (builder note 37), is a
        // 6/8 jig, as every catalogue jig became. Skipped instead, the import would then remove every
        // jig as "no longer in the file".
        if (name.equals("JIG")) {
            return TuneType.JIG_6_8;
        }
        try {
            return TuneType.valueOf(name);
        } catch (IllegalArgumentException notOne) {
            return null;
        }
    }

    /** CSV rows (RFC 4180): fields split on commas, a quoted field may hold commas, "" and line breaks. */
    static List<List<String>> rows(String csv) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < csv.length(); i++) {
            char c = csv.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < csv.length() && csv.charAt(i + 1) == '"') {
                    field.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    field.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                row.add(field.toString());
                field.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < csv.length() && csv.charAt(i + 1) == '\n') {
                    i++;
                }
                row.add(field.toString());
                field.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else {
                field.append(c);
            }
        }
        if (!field.isEmpty() || !row.isEmpty()) {
            row.add(field.toString());
            rows.add(row);
        }
        return rows;
    }
}
