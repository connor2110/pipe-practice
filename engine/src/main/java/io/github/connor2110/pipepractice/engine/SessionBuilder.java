package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.FixedSet;
import io.github.connor2110.pipepractice.engine.model.Format;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Fills a session plan's blocks, in order, with tunes and fixed sets. This is where the rules of
 * PLAN.md section 5 that choose tunes live: see {@link Draft#tuneOrder}.
 */
final class SessionBuilder {

    private final Repertoire repertoire;
    private final PracticeLog log;
    private final LocalDate date;
    private final Optional<LocalDate> finalDaysStart;
    private final List<Block> blocks;
    private final Duration rest;

    SessionBuilder(RecommendationRequest request, List<Block> blocks) {
        this.repertoire = request.repertoire();
        this.log = request.log();
        this.date = request.date();
        this.finalDaysStart = DateCoverage.finalDaysStart(request.settings(), request.date());
        this.blocks = blocks;
        this.rest = request.settings().rest();
    }

    /**
     * Fills the blocks, block {@code i} with {@code counts.get(i)} items. Building again with other
     * counts starts afresh from the log, so the result never depends on an earlier build.
     */
    Session build(List<Integer> counts) {
        Built built = fill(counts);
        return new Session(built.items().stream().flatMap(List::stream).toList(), built.notices(), rest);
    }

    /** The same session, as the items of each block in block order (for a {@link LengthFitter}). */
    List<List<PracticeItem>> buildByBlock(List<Integer> counts) {
        return fill(counts).items();
    }

    private record Built(List<List<PracticeItem>> items, List<String> notices) {
    }

    private Built fill(List<Integer> counts) {
        Draft draft = new Draft(PlayHistory.of(log, date));
        List<List<PracticeItem>> items = new ArrayList<>();
        Set<String> notices = new LinkedHashSet<>();
        for (int i = 0; i < blocks.size(); i++) {
            ItemKind kind = blocks.get(i).kind();
            List<PracticeItem> blockItems = new ArrayList<>();
            for (int n = 0; n < counts.get(i); n++) {
                Optional<PracticeItem> item = draft.fill(kind);
                if (item.isPresent()) {
                    blockItems.add(item.get());
                } else {
                    notices.add(whyUnfilled(kind));
                }
            }
            items.add(List.copyOf(blockItems));
        }
        return new Built(List.copyOf(items), List.copyOf(notices));
    }

    /**
     * One more item of this kind for a session that already has {@code tonight} in it, picked by
     * the same rules as {@link #build}: tonight's items count as played. Tunes and fixed sets in
     * {@code avoid} (ids) are used only if nothing else of their type is left.
     */
    Optional<PracticeItem> fillAfter(List<PracticeItem> tonight, ItemKind kind, Set<String> avoid) {
        Draft draft = new Draft(PlayHistory.of(log, date), avoid);
        tonight.forEach(draft::count);
        return draft.fill(kind);
    }

    private String whyUnfilled(ItemKind kind) {
        return switch (kind) {
            case ItemKind.OfFormat(String formatId) -> {
                Format format = repertoire.format(formatId).orElseThrow();
                TuneType missing = format.slots().stream()
                        .filter(type -> repertoire.inRotation(type).isEmpty())
                        .findFirst()
                        .orElseThrow();
                yield "No " + missing.pluralName() + " in rotation, so the " + format.name() + " was left out.";
            }
            case ItemKind.OfType(TuneType type, int _) ->
                    "No " + type.pluralName() + " in rotation, so they were left out.";
            case ItemKind.AnyFixedSet() -> "No fixed sets in rotation, so the fixed set was left out.";
            case ItemKind.NamedFixedSet(String id) ->
                    "The fixed set " + repertoire.fixedSet(id).orElseThrow().name() + " is paused, so it was left out.";
            // A timed block needs nothing in rotation, so it's always filled.
            case ItemKind.Timed _ -> throw new IllegalStateException("A timed block is always filled");
        };
    }

    /** One session being filled: the history so far, plus what has been picked tonight. */
    private final class Draft {

        private final PlayHistory history;
        private final Set<String> avoid;
        private final Map<String, Integer> tunesTonight = new HashMap<>();
        private final Map<String, Integer> fixedSetsTonight = new HashMap<>();

        Draft(PlayHistory history) {
            this(history, Set.of());
        }

        Draft(PlayHistory history, Set<String> avoid) {
            this.history = history;
            this.avoid = avoid;
        }

        /** Counts an item already in tonight's session as played. */
        void count(PracticeItem item) {
            if (item instanceof PracticeItem.FixedSetItem set) {
                countFixedSet(set.fixedSet());
                return;
            }
            item.tunes().forEach(this::countTune);
            history.addPairings(date, item.tunes().stream().map(Tune::id).toList());
        }

        /** One more play tonight of this tune. */
        private void countTune(Tune tune) {
            tunesTonight.merge(tune.id(), 1, Integer::sum);
            history.addTunePlay(date, tune.id());
        }

        /** A fixed set played tonight: a play of the set, and of each of its tunes (never a pairing). */
        private void countFixedSet(FixedSet set) {
            fixedSetsTonight.merge(set.id(), 1, Integer::sum);
            history.addFixedSetPlay(date, set.id());
            repertoire.tunesOf(set).forEach(this::countTune);
        }

        /** The next item of this kind, or empty if nothing in rotation can fill it. */
        Optional<PracticeItem> fill(ItemKind kind) {
            return switch (kind) {
                case ItemKind.OfFormat(String formatId) -> {
                    Format format = repertoire.format(formatId).orElseThrow();
                    yield pickTunes(format.slots(), false).map(tunes -> new PracticeItem.Combination(format, tunes));
                }
                case ItemKind.OfType(TuneType type, int size) ->
                        pickTunes(Collections.nCopies(size, type), true).map(tunes -> new PracticeItem.Group(type, tunes));
                case ItemKind.AnyFixedSet() ->
                        pickFixedSet(repertoire.fixedSets().stream().filter(FixedSet::inRotation).toList());
                case ItemKind.NamedFixedSet(String id) ->
                        pickFixedSet(repertoire.fixedSet(id).filter(FixedSet::inRotation).stream().toList());
                case ItemKind.Timed(String label, Duration length) ->
                        Optional.of(new PracticeItem.Timed(label, length));
            };
        }

        /**
         * Fills the slots one after another, so each choice can avoid pairings with the earlier ones.
         * {@code byKey}: a set of tunes of one type, where keys count (Connor, 5 Dec 2026); never a
         * format's combination, such as an MSR or a hornpipe and jig.
         */
        private Optional<List<Tune>> pickTunes(List<TuneType> slots, boolean byKey) {
            if (slots.stream().anyMatch(type -> repertoire.inRotation(type).isEmpty())) {
                return Optional.empty();
            }
            List<Tune> chosen = new ArrayList<>();
            for (TuneType type : slots) {
                Tune tune = repertoire.inRotation(type).stream().min(tuneOrder(chosen, byKey)).orElseThrow();
                chosen.add(tune);
                // From now on it counts as played, for the rest of this item and of the session.
                countTune(tune);
            }
            history.addPairings(date, chosen.stream().map(Tune::id).toList());
            return Optional.of(chosen);
        }

        /**
         * The order in which tunes of one type are preferred, best first. Each step only breaks
         * ties left by the steps before it.
         */
        private Comparator<Tune> tuneOrder(List<Tune> chosenForThisItem, boolean byKey) {
            return Comparator
                    // Never the same tune twice in one item while another of the type is free. Once
                    // every tune is in the item, the counts tonight decide which repeats (below).
                    .comparingInt((Tune tune) -> chosenForThisItem.contains(tune) ? 1 : 0)
                    // A tune the piper just removed comes next to last (only when replacing an item).
                    .thenComparingInt(tune -> avoid.contains(tune.id()) ? 1 : 0)
                    // The date rule: in the final 14 days, a tune not yet played in them comes first.
                    .thenComparingInt(tune -> needsPlayBeforeDate(tune) ? 0 : 1)
                    // Use every other tune of the type before repeating one tonight. Weighed like
                    // the balance below, so a focus tune can come twice before another comes again.
                    .thenComparingInt(tune -> tune.weighedPlays(tunesTonight.getOrDefault(tune.id(), 0)))
                    // Rule 1, tune balance: fewest plays in the last 4 weeks, tonight's included. A
                    // focus tune's count for half, so it comes up about twice as often.
                    .thenComparingInt(tune -> tune.weighedPlays(history.tunePlays(tune.id())))
                    // Tune keys (with them on), only in a set of tunes of one type: among tunes
                    // equally behind, one in a key the set hasn't got yet comes first, ahead of
                    // pairing variety (Connor, 5 Dec 2026). A tune with no key never clashes.
                    .thenComparingInt(tune -> byKey && keyClashes(tune, chosenForThisItem) ? 1 : 0)
                    // Rule 2, pairing variety: among tunes equally behind, the one paired least
                    // often with the tunes already chosen for this item.
                    .thenComparingInt(tune -> pairingsWith(tune, chosenForThisItem))
                    // Then the longest since last played. Never played comes first.
                    .thenComparing(tune -> history.tuneLastPlayed(tune.id()).orElse(LocalDate.MIN))
                    // Finally a stable order, the repertoire's own, so the result is repeatable.
                    .thenComparingInt(tune -> repertoire.tunes().indexOf(tune));
        }

        private boolean needsPlayBeforeDate(Tune tune) {
            return finalDaysStart.isPresent() && !history.tunePlayedSince(tune.id(), finalDaysStart.get());
        }

        private static boolean keyClashes(Tune tune, List<Tune> chosen) {
            return tune.key() != null
                    && chosen.stream().anyMatch(other -> other.type() == tune.type() && other.key() == tune.key());
        }

        private int pairingsWith(Tune tune, List<Tune> chosen) {
            return chosen.stream().mapToInt(other -> history.pairings(tune.id(), other.id())).sum();
        }

        /** The most-behind fixed set of the candidates. Fixed sets are balanced only against each other. */
        private Optional<PracticeItem> pickFixedSet(List<FixedSet> candidates) {
            Comparator<FixedSet> order = Comparator
                    .comparingInt((FixedSet set) -> avoid.contains(set.id()) ? 1 : 0)
                    .thenComparingInt(set -> needsPlayBeforeDate(set) ? 0 : 1)
                    .thenComparingInt(set -> fixedSetsTonight.getOrDefault(set.id(), 0))
                    .thenComparingInt(set -> history.fixedSetPlays(set.id()))
                    .thenComparing(set -> history.fixedSetLastPlayed(set.id()).orElse(LocalDate.MIN))
                    .thenComparingInt(set -> repertoire.fixedSets().indexOf(set));
            Optional<FixedSet> best = candidates.stream().min(order);
            best.ifPresent(this::countFixedSet);
            return best.map(set -> new PracticeItem.FixedSetItem(set, repertoire.tunesOf(set)));
        }

        private boolean needsPlayBeforeDate(FixedSet set) {
            return finalDaysStart.isPresent() && !history.fixedSetPlayedSince(set.id(), finalDaysStart.get());
        }
    }
}
