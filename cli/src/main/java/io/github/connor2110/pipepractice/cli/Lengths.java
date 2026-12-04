package io.github.connor2110.pipepractice.cli;

import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Tune and session lengths written the way pipers write them: minutes and seconds, "1:50". */
public final class Lengths {

    private static final Pattern MINUTES_SECONDS = Pattern.compile("(\\d+):([0-5]\\d)");

    private Lengths() {
    }

    /** Parses "m:ss", such as "1:50" or "12:00". */
    public static Duration parse(String text) {
        Matcher matcher = MINUTES_SECONDS.matcher(text.strip());
        if (!matcher.matches()) {
            throw new IllegalArgumentException("A length is minutes and seconds, such as 1:50, not: " + text);
        }
        return Duration.ofMinutes(Long.parseLong(matcher.group(1))).plusSeconds(Long.parseLong(matcher.group(2)));
    }

    /** Formats as "m:ss"; minutes go above 59 rather than adding hours: "75:00". */
    public static String format(Duration length) {
        return "%d:%02d".formatted(length.toMinutes(), length.toSecondsPart());
    }
}
