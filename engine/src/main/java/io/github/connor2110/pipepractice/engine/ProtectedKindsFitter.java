package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.model.Format;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The drop and add order Connor decided (PLAN.md section 5, rule 4).
 *
 * <p>MSRs, piobaireachd and fixed sets are protected: a session keeps at least one of each of
 * those kinds the plan has. Pipers use 6/8s and 3/4s as warm-ups, so a good short session is those
 * plus one MSR and one piobaireachd. Dropping, until the session fits:
 * <ol>
 *   <li>the extras of a protected kind the session has two or more of (two MSRs become one);
 *   <li>then the other items (3/4s, 6/8s, hornpipe and jig, and so on);
 *   <li>then a timed block, such as a warm-up (Connor, 5 Dec 2026: it may be dropped);
 *   <li>last of all, the final MSR, piobaireachd or fixed set.
 * </ol>
 * Within a step, the item whose tunes least need a play goes first, ties going to the later item.
 * Adding mirrors it, in rounds (Connor, 4 Dec 2026): each round adds at most one more of each
 * block, the other items first, then the protected kinds, the item that most needs a play first,
 * ties going to the earlier block. Rounds go on until nothing more fits. A timed block is never
 * added: a longer night brings more tunes, not another warm-up.
 */
public final class ProtectedKindsFitter implements LengthFitter {

    /** The kinds of item a session keeps at least one of. */
    enum Protected { MSR, PIOBAIREACHD, FIXED_SET }

    static Optional<Protected> protectedKind(ItemKind kind) {
        return switch (kind) {
            case ItemKind.OfFormat(String formatId) when formatId.equals(Format.MSR.id()) -> Optional.of(Protected.MSR);
            case ItemKind.OfType(TuneType type, int _) when type == TuneType.PIOBAIREACHD ->
                    Optional.of(Protected.PIOBAIREACHD);
            case ItemKind.AnyFixedSet() -> Optional.of(Protected.FIXED_SET);
            case ItemKind.NamedFixedSet _ -> Optional.of(Protected.FIXED_SET);
            default -> Optional.empty();
        };
    }

    /** One item of the session: its block, its place in the session, and its protected kind. */
    private record Placed(int block, int position, PracticeItem item, Optional<Protected> kind) {
    }

    @Override
    public List<Integer> shrink(Fitting fitting) {
        List<Integer> counts = new ArrayList<>(fitting.plannedCounts());
        while (true) {
            List<List<PracticeItem>> session = fitting.build().apply(counts);
            if (Fitting.total(session).compareTo(fitting.length()) <= 0) {
                return List.copyOf(counts);
            }
            Optional<Placed> next = nextToDrop(fitting, session);
            if (next.isEmpty()) {
                return List.copyOf(counts); // Nothing left to drop.
            }
            int block = next.get().block();
            counts.set(block, counts.get(block) - 1);
        }
    }

    private Optional<Placed> nextToDrop(Fitting fitting, List<List<PracticeItem>> session) {
        List<Placed> items = new ArrayList<>();
        for (int block = 0; block < session.size(); block++) {
            for (PracticeItem item : session.get(block)) {
                items.add(new Placed(block, items.size(), item, protectedKind(fitting.blocks().get(block).kind())));
            }
        }
        Map<Protected, Integer> perKind = new EnumMap<>(Protected.class);
        items.forEach(placed -> placed.kind().ifPresent(kind -> perKind.merge(kind, 1, Integer::sum)));

        List<Predicate<Placed>> steps = List.of(
                placed -> placed.kind().isPresent() && perKind.get(placed.kind().get()) >= 2,
                placed -> placed.kind().isEmpty() && !(placed.item() instanceof PracticeItem.Timed),
                placed -> placed.item() instanceof PracticeItem.Timed,
                placed -> placed.kind().isPresent());
        // Least need first; on a tie, the later item.
        Comparator<Placed> order = Comparator.<Placed>comparingInt(placed -> fitting.need().applyAsInt(placed.item()))
                .thenComparing(Placed::position, Comparator.reverseOrder());
        for (Predicate<Placed> step : steps) {
            Optional<Placed> chosen = items.stream().filter(step).min(order);
            if (chosen.isPresent()) {
                return chosen;
            }
        }
        return Optional.empty();
    }

    @Override
    public List<Integer> grow(Fitting fitting) {
        List<Integer> counts = new ArrayList<>(fitting.plannedCounts());
        List<List<PracticeItem>> session = fitting.build().apply(counts);
        // In rounds: each round adds at most one more of each block, the other items first, then
        // the protected kinds. Rounds go on until nothing more fits.
        boolean addedThisRound = true;
        while (addedThisRound) {
            addedThisRound = false;
            Set<Integer> addedTo = new HashSet<>();
            for (boolean protectedStep : new boolean[] {false, true}) {
                Optional<Addition> next;
                while ((next = bestAddition(fitting, counts, session, protectedStep, addedTo)).isPresent()) {
                    counts = next.get().counts();
                    session = next.get().session();
                    addedTo.add(next.get().block());
                    addedThisRound = true;
                }
            }
        }
        return List.copyOf(counts);
    }

    /** One more item for a block: the counts and session with it. */
    private record Addition(int block, List<Integer> counts, List<List<PracticeItem>> session) {
    }

    /**
     * Of the blocks of this step not yet added to this round, the one whose new item most needs a
     * play and still fits; on a tie, the earlier block.
     */
    private static Optional<Addition> bestAddition(Fitting fitting, List<Integer> counts,
            List<List<PracticeItem>> session, boolean protectedStep, Set<Integer> addedTo) {
        Optional<Addition> best = Optional.empty();
        int bestNeed = Integer.MIN_VALUE;
        for (int block = 0; block < counts.size(); block++) {
            ItemKind kind = fitting.blocks().get(block).kind();
            if (addedTo.contains(block) || kind instanceof ItemKind.Timed
                    || protectedKind(kind).isPresent() != protectedStep) {
                continue;
            }
            List<Integer> trial = new ArrayList<>(counts);
            trial.set(block, trial.get(block) + 1);
            List<List<PracticeItem>> longer = fitting.build().apply(trial);
            List<PracticeItem> blockItems = longer.get(block);
            boolean added = blockItems.size() > session.get(block).size();
            if (!added || Fitting.total(longer).compareTo(fitting.length()) > 0) {
                continue;
            }
            int need = fitting.need().applyAsInt(blockItems.getLast());
            if (need > bestNeed) {
                best = Optional.of(new Addition(block, trial, longer));
                bestNeed = need;
            }
        }
        return best;
    }
}
