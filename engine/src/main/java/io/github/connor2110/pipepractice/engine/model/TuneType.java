package io.github.connor2110.pipepractice.engine.model;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

/**
 * The kinds of tune a piper plays. Balance is always within one type: 2/4 marches against other
 * 2/4 marches, never against 6/8s or reels.
 *
 * <p>A retreat march is not a type of its own; it goes under its time signature.
 *
 * <p>The default lengths are estimates from PLAN.md section 4 (beats divided by tempo), not
 * measurements. A piobaireachd has no single default: it is short, medium or long (see
 * {@link PiobaireachdLength}).
 */
public enum TuneType {
    MARCH_2_4("2/4 march", "2/4 marches", Duration.ofSeconds(110)),
    MARCH_3_4("3/4 march", "3/4 marches", Duration.ofSeconds(70)),
    MARCH_6_8("6/8 march", "6/8 marches", Duration.ofSeconds(95)),
    MARCH_9_8("9/8 march", "9/8 marches", Duration.ofSeconds(70)),
    STRATHSPEY("strathspey", "strathspeys", Duration.ofSeconds(65)),
    REEL("reel", "reels", Duration.ofSeconds(50)),
    HORNPIPE("hornpipe", "hornpipes", Duration.ofSeconds(95)),
    JIG("jig", "jigs", Duration.ofSeconds(65)),
    SLOW_AIR("slow air", "slow airs", Duration.ofSeconds(105)),
    PIOBAIREACHD("piobaireachd", "piobaireachds", null);

    private final String displayName;
    private final String pluralName;
    private final Duration defaultLength;

    TuneType(String displayName, String pluralName, Duration defaultLength) {
        this.displayName = displayName;
        this.pluralName = pluralName;
        this.defaultLength = defaultLength;
    }

    /** The name a piper would use, such as "2/4 march". */
    public String displayName() {
        return displayName;
    }

    /** The plural, such as "2/4 marches", for plain-English messages. */
    public String pluralName() {
        return pluralName;
    }

    /** The default length for a new tune of this type; empty for a piobaireachd. */
    public Optional<Duration> defaultLength() {
        return Optional.ofNullable(defaultLength);
    }

    /** Finds a type by its display name, ignoring case: "2/4 march", "reel", "piobaireachd". */
    public static TuneType fromDisplayName(String name) {
        return Arrays.stream(values())
                .filter(type -> type.displayName.equalsIgnoreCase(name.strip()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown tune type: " + name));
    }
}
