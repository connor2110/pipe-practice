package io.github.connor2110.pipepractice.cli.json;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import io.github.connor2110.pipepractice.engine.log.PlayedItem;
import io.github.connor2110.pipepractice.engine.log.PlayedTune;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** The practice log as JSON: every session played, oldest first. */
public record LogFile(List<SessionJson> sessions) {

    /** {@code date} is "2026-12-04"; {@code plan} is the plan's id, or missing for an off-plan session. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SessionJson(String date, String plan, List<ItemJson> items) {
    }

    /** {@code tunes}, each played or not, with a {@code fixedSet} id when they were a fixed set. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    // "complete" is the old way a set was logged: known, so the read gets to the message saying how to fix it.
    @JsonIgnoreProperties("complete")
    public record ItemJson(String fixedSet, List<PlayedTuneJson> tunes) {
    }

    public record PlayedTuneJson(String id, boolean played) {
    }

    public PracticeLog toLog() {
        if (sessions == null) {
            return PracticeLog.EMPTY;
        }
        return new PracticeLog(sessions.stream()
                .map(session -> new LoggedSession(
                        LocalDate.parse(Objects.requireNonNull(session.date(), "Every logged session needs a date")),
                        Optional.ofNullable(session.plan()),
                        session.items() == null ? List.of() : session.items().stream().map(LogFile::toItem).toList()))
                .toList());
    }

    public static LogFile from(PracticeLog log) {
        return new LogFile(log.sessions().stream()
                .map(session -> new SessionJson(session.date().toString(), session.sessionPlanId().orElse(null),
                        session.items().stream().map(LogFile::fromItem).toList()))
                .toList());
    }

    private static PlayedItem toItem(ItemJson item) {
        if (item.tunes() == null && item.fixedSet() != null) {
            // Before the log recorded a set's tunes, a set was {"fixedSet": ..., "complete": ...}.
            throw new IllegalArgumentException("The log has the fixed set " + item.fixedSet() + " without its tunes. "
                    + "Logs now record each tune of a set, played or not: give it \"tunes\": "
                    + "[{\"id\": ..., \"played\": true}, ...] in the set's order.");
        }
        if (item.tunes() == null) {
            throw new IllegalArgumentException("A logged item needs its tunes: " + item);
        }
        List<PlayedTune> tunes = item.tunes().stream().map(tune -> new PlayedTune(tune.id(), tune.played())).toList();
        return item.fixedSet() == null
                ? new PlayedItem.TunesPlayed(tunes)
                : new PlayedItem.FixedSetPlayed(item.fixedSet(), tunes);
    }

    private static ItemJson fromItem(PlayedItem item) {
        return switch (item) {
            case PlayedItem.TunesPlayed tunes -> new ItemJson(null, toJson(tunes.tunes()));
            case PlayedItem.FixedSetPlayed set -> new ItemJson(set.fixedSetId(), toJson(set.tunes()));
        };
    }

    private static List<PlayedTuneJson> toJson(List<PlayedTune> tunes) {
        return tunes.stream().map(tune -> new PlayedTuneJson(tune.tuneId(), tune.played())).toList();
    }
}
