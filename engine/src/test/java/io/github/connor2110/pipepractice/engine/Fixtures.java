package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import io.github.connor2110.pipepractice.engine.log.PlayedItem;
import io.github.connor2110.pipepractice.engine.log.PlayedTune;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.Format;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import io.github.connor2110.pipepractice.engine.model.Settings;
import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/** Small builders for made-up test data. */
final class Fixtures {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 4);

    private Fixtures() {
    }

    /** {@code count} tunes of a type with the type's default length, ids such as "reel-1". */
    static List<Tune> tunes(TuneType type, int count) {
        return tunes(type, count, type.defaultLength().orElse(Duration.ofMinutes(12)));
    }

    static List<Tune> tunes(TuneType type, int count, Duration length) {
        String prefix = type.name().toLowerCase().replace('_', '-');
        return IntStream.rangeClosed(1, count)
                .mapToObj(i -> Tune.of(prefix + "-" + i, type.displayName() + " " + i, type, length))
                .toList();
    }

    @SafeVarargs
    static Repertoire repertoire(List<Tune>... tuneLists) {
        List<Tune> all = new ArrayList<>();
        for (List<Tune> tunes : tuneLists) {
            all.addAll(tunes);
        }
        return Repertoire.ofTunes(all);
    }

    static SessionPlan plan(String id, int position, Block... blocks) {
        return new SessionPlan(id, "Plan " + id, position, List.of(blocks));
    }

    static Block msrs(int count) {
        return new Block(new ItemKind.OfFormat(Format.MSR.id()), count);
    }

    static Block group(TuneType type, int size, int count) {
        return new Block(new ItemKind.OfType(type, size), count);
    }

    static Settings usual(int minutes) {
        return Settings.usualLength(Duration.ofMinutes(minutes));
    }

    /** A session of items played in full, following a plan. */
    static LoggedSession session(LocalDate date, String planId, PlayedItem... items) {
        return new LoggedSession(date, Optional.ofNullable(planId), List.of(items));
    }

    /** Tunes played together, in full. */
    static PlayedItem played(String... tuneIds) {
        return new PlayedItem.TunesPlayed(Arrays.stream(tuneIds).map(id -> new PlayedTune(id, true)).toList());
    }

    /** A fixed set as logged, tune by tune: see {@link #tune} and {@link #skipped}. */
    static PlayedItem set(String fixedSetId, PlayedTune... tunes) {
        return new PlayedItem.FixedSetPlayed(fixedSetId, List.of(tunes));
    }

    static PlayedTune tune(String tuneId) {
        return new PlayedTune(tuneId, true);
    }

    static PlayedTune skipped(String tuneId) {
        return new PlayedTune(tuneId, false);
    }

    static PracticeLog log(LoggedSession... sessions) {
        return new PracticeLog(List.of(sessions));
    }

    static RecommendationRequest request(
            Repertoire repertoire, List<SessionPlan> plans, Settings settings, PracticeLog log, Duration length) {
        return new RecommendationRequest(repertoire, plans, settings, log, TODAY, length, Optional.empty());
    }

    static RecommendationRequest request(Repertoire repertoire, SessionPlan plan, PracticeLog log) {
        return RecommendationRequest.usual(repertoire, List.of(plan), usual(60), log, TODAY);
    }

    static List<String> ids(PracticeItem item) {
        return item.tunes().stream().map(Tune::id).toList();
    }

    static List<String> ids(Session session) {
        return session.items().stream().flatMap(item -> item.tunes().stream()).map(Tune::id).toList();
    }
}
