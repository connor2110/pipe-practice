package io.github.connor2110.pipepractice.cli;

import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads an item kind from the command line: "msr", "3/4 march x3", "piobaireachd", "set", "set:ID". */
final class ItemKinds {

    private static final Pattern TYPE_WITH_COUNT = Pattern.compile("(.+?)(?:\\s+x(\\d+))?");

    private ItemKinds() {
    }

    static ItemKind parse(String text, Repertoire repertoire) {
        String value = text.strip();
        if (value.equalsIgnoreCase("set")) {
            return new ItemKind.AnyFixedSet();
        }
        if (value.regionMatches(true, 0, "set:", 0, 4)) {
            return new ItemKind.NamedFixedSet(value.substring(4));
        }
        if (repertoire.format(value).isPresent()) {
            return new ItemKind.OfFormat(value);
        }
        Matcher matcher = TYPE_WITH_COUNT.matcher(value);
        try {
            if (matcher.matches()) {
                int size = matcher.group(2) == null ? 1 : Integer.parseInt(matcher.group(2));
                return new ItemKind.OfType(TuneType.fromDisplayName(matcher.group(1)), size);
            }
        } catch (IllegalArgumentException e) {
            // Not a tune type either; fall through to the message below.
        }
        throw new IllegalArgumentException("Can't add \"" + text
                + "\": give a format id such as msr, a tune type such as \"3/4 march x3\", set, or set:ID");
    }
}
