package io.github.connor2110.pipepractice.cli.json;

import io.github.connor2110.pipepractice.cli.Lengths;
import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.FixedSet;
import io.github.connor2110.pipepractice.engine.model.Format;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import io.github.connor2110.pipepractice.engine.model.Settings;
import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneKey;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * The repertoire file as JSON. These records mirror the file's shape and keep JSON concerns out of
 * the engine; {@link #toSetup()} turns them into engine types, which check everything.
 */
public record RepertoireFile(
        SettingsJson settings,
        List<TuneJson> tunes,
        List<FormatJson> formats,
        List<FixedSetJson> fixedSets,
        List<SessionPlanJson> sessionPlans) {

    /**
     * {@code targetDate} is optional, as "2027-01-09". {@code rest} is the rest between every two
     * items, as "m:ss": optional, 2:00 unless given, as in the app; "0:00" for none.
     */
    public record SettingsJson(int usualMinutes, String targetDate, String rest) {

        /** The app's rest unless the file says otherwise (PLAN.md section 9). */
        static final String USUAL_REST = "2:00";
    }

    /**
     * A tune. {@code length} is "m:ss"; a piobaireachd may say "short", "medium" or "long"
     * instead. Leave it out to use the type's default. {@code inRotation} defaults to true.
     * {@code focus} (a focus tune, about twice as often) defaults to false; {@code key} is "A",
     * "D", "B minor" or "G", or left out. In the file they count as written: there is no
     * Advanced switch here.
     */
    public record TuneJson(String id, String name, String type, String length, String notes, Boolean inRotation,
            Boolean focus, String key) {
    }

    /** One of the piper's own formats; {@code slots} are tune type names. */
    public record FormatJson(String id, String name, List<String> slots) {
    }

    public record FixedSetJson(String id, String name, List<String> tunes, Boolean inRotation) {
    }

    public record SessionPlanJson(String id, String name, int position, List<BlockJson> blocks) {
    }

    /**
     * One block. Set exactly one of: {@code format} (a format id), {@code type} (a tune type, with
     * {@code size} tunes, default 1), {@code fixedSet} (a fixed set id), {@code anyFixedSet} (true)
     * or {@code timed} (a warm-up or the like: its name, with {@code minutes}). {@code count}
     * defaults to 1.
     */
    public record BlockJson(String format, String type, Integer size, String fixedSet, Boolean anyFixedSet,
            String timed, Integer minutes, Integer count) {
    }

    /** The engine's view of this file. Throws IllegalArgumentException, naming the problem. */
    public PracticeSetup toSetup() {
        Objects.requireNonNull(settings, "The repertoire file needs settings");
        Repertoire repertoire = new Repertoire(
                map(tunes, RepertoireFile::toTune),
                map(formats, format -> new Format(format.id(), format.name(),
                        map(format.slots(), TuneType::fromDisplayName))),
                map(fixedSets, set -> new FixedSet(set.id(), set.name(), set.tunes(),
                        Objects.requireNonNullElse(set.inRotation(), true))));
        List<SessionPlan> plans = map(sessionPlans, plan -> new SessionPlan(plan.id(), plan.name(), plan.position(),
                map(plan.blocks(), RepertoireFile::toBlock)));
        Settings engineSettings = new Settings(Duration.ofMinutes(settings.usualMinutes()),
                Optional.ofNullable(settings.targetDate()).map(LocalDate::parse),
                Lengths.parse(Objects.requireNonNullElse(settings.rest(), SettingsJson.USUAL_REST)));
        return new PracticeSetup(repertoire, plans, engineSettings);
    }

    private static Tune toTune(TuneJson tune) {
        TuneType type = TuneType.fromDisplayName(Objects.requireNonNull(tune.type(), "Tune " + tune.id() + " needs a type"));
        return new Tune(tune.id(), tune.name(), type, length(tune, type), tune.notes(),
                Objects.requireNonNullElse(tune.inRotation(), true), Boolean.TRUE.equals(tune.focus()),
                tune.key() == null ? null : key(tune.id(), tune.key()));
    }

    /** "A", "D", "B minor" or "G" (or the engine's names, such as B_MINOR), any case. */
    private static TuneKey key(String tuneId, String key) {
        return Arrays.stream(TuneKey.values())
                .filter(value -> value.displayName().equalsIgnoreCase(key.strip()) || value.name().equalsIgnoreCase(key.strip()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Tune " + tuneId + " has key " + key + ": a key is A, D, B minor or G"));
    }

    private static Duration length(TuneJson tune, TuneType type) {
        String length = tune.length();
        if (length == null) {
            return type.defaultLength().orElseThrow(() -> new IllegalArgumentException(
                    "Tune " + tune.id() + " needs a length: short, medium, long or m:ss"));
        }
        if (type == TuneType.PIOBAIREACHD) {
            Optional<PiobaireachdLength> named = Arrays.stream(PiobaireachdLength.values())
                    .filter(value -> value.name().equalsIgnoreCase(length.strip()))
                    .findFirst();
            if (named.isPresent()) {
                return named.get().length();
            }
        }
        return Lengths.parse(length);
    }

    private static Block toBlock(BlockJson block) {
        int count = Objects.requireNonNullElse(block.count(), 1);
        List<ItemKind> kinds = new ArrayList<>();
        if (block.format() != null) {
            kinds.add(new ItemKind.OfFormat(block.format()));
        }
        if (block.type() != null) {
            kinds.add(new ItemKind.OfType(TuneType.fromDisplayName(block.type()), Objects.requireNonNullElse(block.size(), 1)));
        }
        if (block.fixedSet() != null) {
            kinds.add(new ItemKind.NamedFixedSet(block.fixedSet()));
        }
        if (Boolean.TRUE.equals(block.anyFixedSet())) {
            kinds.add(new ItemKind.AnyFixedSet());
        }
        if (block.timed() != null) {
            if (block.minutes() == null) {
                throw new IllegalArgumentException("A timed block needs its minutes: " + block);
            }
            kinds.add(new ItemKind.Timed(block.timed(), Duration.ofMinutes(block.minutes())));
        } else if (block.minutes() != null) {
            throw new IllegalArgumentException("Only a timed block takes minutes: " + block);
        }
        if (kinds.size() != 1) {
            throw new IllegalArgumentException(
                    "A block needs exactly one of format, type, fixedSet, anyFixedSet or timed: " + block);
        }
        // Several tunes of one type are one item (docs/PLAN.md section 9), as the app saves them:
        // "2 sets of 3" is one set of 6, at most 20. Piobaireachd are each an item of their own.
        if (kinds.getFirst() instanceof ItemKind.OfType(TuneType type, int size)) {
            long tunes = (long) size * count;
            if (tunes > 20) {
                throw new IllegalArgumentException("A block of one type takes at most 20 tunes: " + block);
            }
            return type == TuneType.PIOBAIREACHD
                    ? new Block(new ItemKind.OfType(type, 1), (int) tunes)
                    : new Block(new ItemKind.OfType(type, (int) tunes), 1);
        }
        return new Block(kinds.getFirst(), count);
    }

    /** Maps a list that may be missing from the file; a missing list is empty. */
    private static <T, R> List<R> map(List<T> values, Function<T, R> mapper) {
        return values == null ? List.of() : values.stream().map(mapper).toList();
    }
}
