package io.github.connor2110.pipepractice.api.assistant;

import static io.github.connor2110.pipepractice.api.assistant.Schemas.arrayOf;
import static io.github.connor2110.pipepractice.api.assistant.Schemas.string;
import static io.github.connor2110.pipepractice.api.assistant.Schemas.tool;

import com.anthropic.models.messages.Tool;
import io.github.connor2110.pipepractice.api.name.TuneNames;
import io.github.connor2110.pipepractice.api.session.PracticeData;
import io.github.connor2110.pipepractice.api.tune.TuneService;
import io.github.connor2110.pipepractice.engine.Progress;
import io.github.connor2110.pipepractice.engine.model.TuneKey;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The look-ups the assistant can make: the piper's own tunes, the tune-name catalogue, and the
 * tune types. Each reads through the same services as the screens, as the signed-in piper, and
 * changes nothing.
 */
@Configuration
class ReadTools {

    /** At most this many catalogue matches per name, and names per look-up. */
    private static final int MATCHES = 5;
    /** At most this many near matches per name, when nothing matches outright. */
    private static final int NEAR = 3;
    private static final int NAMES = 100;

    /**
     * A tune as Claude gets it: all it needs to place or plan, but not the piper's notes, which
     * can say anything and which nothing the assistant does needs (docs/PRIVACY.md, "The assistant").
     */
    record ListedTune(long id, String name, TuneType type, int lengthSeconds, Integer parts, boolean inRotation,
            boolean focus, TuneKey key) {
    }

    /**
     * A tune with how often it was played in the last 4 weeks (Progress's own window) and when it
     * was last played at all, from the practice log: only that, not the nights themselves
     * (docs/PRIVACY.md, "The assistant").
     */
    record LastPlayed(long id, String name, TuneType type, boolean inRotation, int playsLast4Weeks, LocalDate lastPlayed) {
    }

    @Bean
    AssistantTool listLastPlayed(PracticeData data) {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return tool("list_last_played", "Each of the piper's tunes with how many times it was played in the "
                        + "last 4 weeks (playsLast4Weeks, not an all-time count), the date it was last played at all "
                        + "(null if never), and today's date: for questions such as what hasn't been played lately.", Map.of());
            }

            @Override
            public Object run(Map<String, Object> input) {
                LocalDate today = LocalDate.now(AssistantAllowance.UK);
                PracticeData.Snapshot snapshot = data.asOf(today);
                List<LastPlayed> tunes = Progress.of(snapshot.repertoire(), snapshot.log(), today).tunes().stream()
                        .map(tune -> new LastPlayed(Long.parseLong(tune.tune().id()), tune.tune().name(), tune.tune().type(),
                                tune.tune().inRotation(), tune.plays(), tune.lastPlayed().orElse(null)))
                        .toList();
                return Map.of("today", today, "tunes", tunes);
            }
        };
    }

    @Bean
    AssistantTool listTunes(TuneService tunes) {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return tool("list_tunes", "The piper's repertoire: every tune with its id, name, type, length in "
                        + "seconds, parts, whether it's in rotation, and whether it's a focus tune.", Map.of());
            }

            @Override
            public Object run(Map<String, Object> input) {
                return tunes.list().stream().map(tune -> new ListedTune(tune.id(), tune.name(), tune.type(),
                        tune.lengthSeconds(), tune.parts(), tune.inRotation(), tune.focus(), tune.key())).toList();
            }
        };
    }

    @Bean
    AssistantTool findInCatalogue(TuneNames names) {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return tool("find_in_catalogue", "Looks names up in Birl's catalogue of well-known pipe tunes, for "
                        + "their usual spelling and type. Returns up to " + MATCHES + " catalogue entries containing "
                        + "each name (matches). When none do, nearMatches lists catalogue names spelt like it, most "
                        + "alike first: a misspelling or a different spelling of the same tune. Use a near match only "
                        + "when it's plainly the same tune, give the catalogue's name, and tell the piper which names "
                        + "you changed. Use this before adding tunes: a tune's type comes from here or from the piper, "
                        + "never from a guess.",
                        Map.of("names", arrayOf(string("A tune name as written"),
                                "The names to look up, at most " + NAMES)));
            }

            @Override
            public Object run(Map<String, Object> input) {
                List<?> asked = input.get("names") instanceof List<?> list ? list : List.of();
                if (asked.size() > NAMES) {
                    throw new IllegalArgumentException("At most " + NAMES + " names at a time");
                }
                return asked.stream()
                        .map(String::valueOf)
                        .map(name -> {
                            List<Map<String, String>> matches = entries(names.search(name, MATCHES));
                            return matches.isEmpty()
                                    ? Map.of("name", name, "matches", matches, "nearMatches", entries(names.near(name, NEAR)))
                                    : Map.of("name", name, "matches", matches);
                        })
                        .toList();
            }
        };
    }

    private static List<Map<String, String>> entries(List<TuneNames.Suggestion> found) {
        return found.stream().map(match -> Map.of("name", match.name(), "type", match.type().name())).toList();
    }

    @Bean
    AssistantTool listTuneTypes() {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return tool("list_tune_types", "The tune types Birl knows, each with its code (used in every other "
                        + "tool) and its name as pipers say it.", Map.of());
            }

            @Override
            public Object run(Map<String, Object> input) {
                return Arrays.stream(TuneType.values())
                        .map(type -> Map.of("type", type.name(), "name", type.displayName()))
                        .toList();
            }
        };
    }
}
