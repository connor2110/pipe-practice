package io.github.connor2110.pipepractice.cli;

import io.github.connor2110.pipepractice.engine.PracticeItem;
import io.github.connor2110.pipepractice.engine.Recommendation;
import io.github.connor2110.pipepractice.engine.RecommendationRequest;
import io.github.connor2110.pipepractice.engine.Recommender;
import io.github.connor2110.pipepractice.engine.Session;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import picocli.CommandLine.Option;

/**
 * The piper's edits to tonight's recommendation. Items are numbered as {@code recommend} prints
 * them; replacements keep their number, additions go at the end, removals happen last.
 */
final class EditOptions {

    @Option(names = "--accept-length-change", description = "Take the suggested drops or additions.")
    boolean acceptLengthChange;

    @Option(names = "--replace", paramLabel = "N", description = "Replace item N with a suggested one. Repeatable.")
    List<Integer> replace = new ArrayList<>();

    @Option(names = "--remove", paramLabel = "N", description = "Remove item N. Repeatable.")
    List<Integer> remove = new ArrayList<>();

    @Option(names = "--add", paramLabel = "ITEM", description = {
            "Add an item, with its tunes filled in. Repeatable. ITEM is a format id (msr,",
            "hornpipe-and-jig), a tune type with an optional count (\"3/4 march x3\",",
            "piobaireachd), \"set\" for any fixed set, or \"set:ID\" for one fixed set."})
    List<String> add = new ArrayList<>();

    /** The edited session, or empty if no edits were asked for. */
    Optional<Session> apply(Recommender recommender, RecommendationRequest request, Recommendation recommendation) {
        if (!acceptLengthChange && replace.isEmpty() && remove.isEmpty() && add.isEmpty()) {
            return Optional.empty();
        }
        Session base = acceptLengthChange ? recommendation.sessionIfAccepted() : recommendation.session();
        List<PracticeItem> items = new ArrayList<>(base.items());
        List<String> notes = new ArrayList<>();

        for (int number : replace) {
            int index = indexOf(number, items);
            recommender.replace(request, items, index).ifPresentOrElse(
                    replacement -> items.set(index, replacement),
                    () -> notes.add("Nothing different can replace item " + number + ", so it stays."));
        }
        for (String text : add) {
            ItemKind kind = ItemKinds.parse(text, request.repertoire());
            recommender.fill(request, items, kind).ifPresentOrElse(
                    items::add,
                    () -> notes.add("Nothing in rotation can fill \"" + text + "\", so it wasn't added."));
        }
        int itemsBeforeAdding = base.items().size();
        remove.stream()
                .map(number -> indexOf(number, items.subList(0, itemsBeforeAdding)))
                .distinct()
                .sorted(Comparator.reverseOrder())
                .forEach(index -> items.remove((int) index));

        return Optional.of(new Session(items, notes, base.rest()));
    }

    private static int indexOf(int number, List<PracticeItem> items) {
        if (number < 1 || number > items.size()) {
            throw new IllegalArgumentException("There is no item " + number + " in tonight's session");
        }
        return number - 1;
    }
}
