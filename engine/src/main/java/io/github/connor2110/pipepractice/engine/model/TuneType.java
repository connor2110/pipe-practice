package io.github.connor2110.pipepractice.engine.model;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The kinds of tune a piper plays. Balance is always within one type: 2/4 marches against other
 * 2/4 marches, never against 6/8s or reels.
 *
 * <p>A retreat march is not a type of its own; it goes under its time signature.
 *
 * <p>The default lengths are estimates from PLAN.md section 4 (beats divided by tempo), not
 * measurements, and assume the type's usual number of parts (PLAN.md section 9). A piobaireachd
 * has no single default: it is short, medium or long (see {@link PiobaireachdLength}), and no parts.
 */
public enum TuneType {
    MARCH_2_4("2/4 march", "2/4 marches", Duration.ofSeconds(110), 4),
    MARCH_3_4("3/4 march", "3/4 marches", Duration.ofSeconds(70), 2),
    // 4/4 and 12/8 marches (Connor, 5 Dec 2026): 2 parts, 1:35.
    MARCH_4_4("4/4 march", "4/4 marches", Duration.ofSeconds(95), 2),
    MARCH_6_8("6/8 march", "6/8 marches", Duration.ofSeconds(95), 4),
    MARCH_9_8("9/8 march", "9/8 marches", Duration.ofSeconds(70), 2),
    MARCH_12_8("12/8 march", "12/8 marches", Duration.ofSeconds(95), 2),
    STRATHSPEY("strathspey", "strathspeys", Duration.ofSeconds(65), 4),
    REEL("reel", "reels", Duration.ofSeconds(50), 4),
    HORNPIPE("hornpipe", "hornpipes", Duration.ofSeconds(95), 4),
    // Jigs by time signature, as the marches are (Connor, 8 Dec 2026: "you generally wouldn't mix
    // these"): 4 parts and 1:05 each, and "9/8 jig", not "slip jig", for now.
    JIG_6_8("6/8 jig", "6/8 jigs", Duration.ofSeconds(65), 4),
    JIG_9_8("9/8 jig", "9/8 jigs", Duration.ofSeconds(65), 4),
    JIG_12_8("12/8 jig", "12/8 jigs", Duration.ofSeconds(65), 4),
    SLOW_AIR("slow air", "slow airs", Duration.ofSeconds(105), 2),
    // Pipers say "piobaireachd" for one or many (Connor, 5 Dec 2026).
    PIOBAIREACHD("piobaireachd", "piobaireachd", null, 0);

    private final String displayName;
    private final String pluralName;
    private final Duration defaultLength;
    private final int usualParts;

    TuneType(String displayName, String pluralName, Duration defaultLength, int usualParts) {
        this.displayName = displayName;
        this.pluralName = pluralName;
        this.defaultLength = defaultLength;
        this.usualParts = usualParts;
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

    /** The parts a tune of this type usually has, which its default length assumes; empty for a piobaireachd. */
    public OptionalInt usualParts() {
        return usualParts == 0 ? OptionalInt.empty() : OptionalInt.of(usualParts);
    }

    /** Finds a type by its display name, ignoring case: "2/4 march", "reel", "piobaireachd". */
    public static TuneType fromDisplayName(String name) {
        return Arrays.stream(values())
                .filter(type -> type.displayName.equalsIgnoreCase(name.strip()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown tune type: " + name));
    }
}
