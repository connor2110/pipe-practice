package io.github.connor2110.pipepractice.engine.model;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Everything the piper plays: their tunes, their own formats and their fixed sets.
 *
 * <p>The order of {@code tunes} and {@code fixedSets} matters: it is the final, stable tie-break
 * when two choices are otherwise equal, so the same inputs always give the same recommendation.
 *
 * @param tunes every tune, in rotation or paused
 * @param formats the piper's own formats; the {@linkplain Format#BUILT_IN built-in} ones are
 *     always available as well
 * @param fixedSets every fixed set, in rotation or paused
 */
public record Repertoire(List<Tune> tunes, List<Format> formats, List<FixedSet> fixedSets) {

    public Repertoire {
        tunes = List.copyOf(tunes);
        formats = List.copyOf(formats);
        fixedSets = List.copyOf(fixedSets);
        Checks.requireUnique(tunes.stream().map(Tune::id).toList(), "tunes");
        Checks.requireUnique(Stream.concat(Format.BUILT_IN.stream(), formats.stream()).map(Format::id).toList(),
                "formats");
        Checks.requireUnique(fixedSets.stream().map(FixedSet::id).toList(), "fixed sets");
        // The fields aren't assigned until the end of this constructor, so check the parameter.
        Set<String> tuneIds = tunes.stream().map(Tune::id).collect(Collectors.toSet());
        for (FixedSet set : fixedSets) {
            for (String tuneId : set.tuneIds()) {
                if (!tuneIds.contains(tuneId)) {
                    throw new IllegalArgumentException(
                            "Fixed set " + set.id() + " has a tune that isn't in the repertoire: " + tuneId);
                }
            }
        }
    }

    /** A repertoire of tunes only, with no own formats or fixed sets. */
    public static Repertoire ofTunes(List<Tune> tunes) {
        return new Repertoire(tunes, List.of(), List.of());
    }

    public Optional<Tune> tune(String id) {
        return tunes.stream().filter(tune -> tune.id().equals(id)).findFirst();
    }

    /** The built-in formats followed by the piper's own. */
    public List<Format> allFormats() {
        return Stream.concat(Format.BUILT_IN.stream(), formats.stream()).toList();
    }

    public Optional<Format> format(String id) {
        return allFormats().stream().filter(format -> format.id().equals(id)).findFirst();
    }

    public Optional<FixedSet> fixedSet(String id) {
        return fixedSets.stream().filter(set -> set.id().equals(id)).findFirst();
    }

    /** The tunes of this type that are in rotation, in repertoire order. */
    public List<Tune> inRotation(TuneType type) {
        return tunes.stream().filter(tune -> tune.type() == type && tune.inRotation()).toList();
    }

    /** The tunes of a fixed set, in playing order. */
    public List<Tune> tunesOf(FixedSet set) {
        return set.tuneIds().stream().map(id -> tune(id).orElseThrow()).toList();
    }

    /** How long a fixed set takes: the total of its tunes. */
    public Duration lengthOf(FixedSet set) {
        return tunesOf(set).stream().map(Tune::length).reduce(Duration.ZERO, Duration::plus);
    }
}
