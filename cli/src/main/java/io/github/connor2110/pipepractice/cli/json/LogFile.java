package io.github.connor2110.pipepractice.cli.json;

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

    /** Either {@code tunes}, each played or not, or a {@code fixedSet} id with {@code complete}. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ItemJson(List<PlayedTuneJson> tunes, String fixedSet, Boolean complete) {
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
        if (item.tunes() != null && item.fixedSet() == null) {
            return new PlayedItem.TunesPlayed(
                    item.tunes().stream().map(tune -> new PlayedTune(tune.id(), tune.played())).toList());
        }
        if (item.fixedSet() != null && item.tunes() == null) {
            return new PlayedItem.FixedSetPlayed(item.fixedSet(), Objects.requireNonNullElse(item.complete(), true));
        }
        throw new IllegalArgumentException("A logged item needs either tunes or a fixedSet: " + item);
    }

    private static ItemJson fromItem(PlayedItem item) {
        return switch (item) {
            case PlayedItem.TunesPlayed tunes -> new ItemJson(
                    tunes.tunes().stream().map(tune -> new PlayedTuneJson(tune.tuneId(), tune.played())).toList(),
                    null, null);
            case PlayedItem.FixedSetPlayed set -> new ItemJson(null, set.fixedSetId(), set.complete());
        };
    }
}
