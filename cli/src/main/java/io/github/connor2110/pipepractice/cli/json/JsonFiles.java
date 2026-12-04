package io.github.connor2110.pipepractice.cli.json;

import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Reads the repertoire and log files and writes the log back. */
public final class JsonFiles {

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES) // Catch typos in field names.
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();

    private JsonFiles() {
    }

    public static PracticeSetup readSetup(Path path) {
        return read(path, RepertoireFile.class).toSetup();
    }

    /** The log in this file; an empty log if the file doesn't exist yet. */
    public static PracticeLog readLog(Path path) {
        if (Files.notExists(path)) {
            return PracticeLog.EMPTY;
        }
        return read(path, LogFile.class).toLog();
    }

    public static void writeLog(Path path, PracticeLog log) {
        try {
            Files.writeString(path, MAPPER.writeValueAsString(LogFile.from(log)) + System.lineSeparator());
        } catch (IOException e) {
            throw new UncheckedIOException("Couldn't write " + path, e);
        }
    }

    private static <T> T read(Path path, Class<T> type) {
        try {
            return MAPPER.readValue(Files.readString(path), type);
        } catch (IOException e) {
            throw new UncheckedIOException("Couldn't read " + path, e);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("Couldn't read " + path + ": " + e.getOriginalMessage(), e);
        }
    }
}
