package io.github.connor2110.pipepractice.api.plan;

import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Duration;

/**
 * One block of a session plan as stored: a kind, the fields that kind uses, and how many. The
 * table's check constraint allows only the right fields for each kind.
 */
@Embeddable
public class PlanBlock {

    /** The kinds of block, as the engine's {@link ItemKind}. TIMED: a warm-up or the like. */
    public enum Kind { FORMAT, TYPE, ANY_FIXED_SET, FIXED_SET, TIMED }

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false)
    private Kind kind;

    @Column(name = "format_id")
    private String formatId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tune_type")
    private TuneType tuneType;

    @Column(name = "size")
    private Integer size;

    @Column(name = "fixed_set_id")
    private Long fixedSetId;

    @Column(name = "count", nullable = false)
    private int count;

    /** For TIMED: the piper's name for it, such as Warm-up. */
    @Column(name = "label")
    private String label;

    /** For TIMED: how long, in minutes. */
    @Column(name = "minutes")
    private Integer minutes;

    /** For JPA. */
    protected PlanBlock() {
    }

    PlanBlock(Kind kind, String formatId, TuneType tuneType, Integer size, Long fixedSetId, int count) {
        this(kind, formatId, tuneType, size, fixedSetId, count, null, null);
    }

    PlanBlock(Kind kind, String formatId, TuneType tuneType, Integer size, Long fixedSetId, int count, String label,
            Integer minutes) {
        this.label = label;
        this.minutes = minutes;
        this.kind = kind;
        this.formatId = formatId;
        this.tuneType = tuneType;
        this.size = size;
        this.fixedSetId = fixedSetId;
        this.count = count;
    }

    /**
     * The engine's block. Formats and fixed sets are referred to by id as text, as the engine knows
     * them. Several tunes of one type are one item however the block counts them (Connor, 5 Dec
     * 2026): a TYPE block of {@code count} sets of {@code size} is one group of size x count tunes,
     * played as one, and dropped or kept whole on a short night.
     */
    public Block toEngine() {
        if (kind == Kind.TYPE) {
            return new Block(new ItemKind.OfType(tuneType, size * count), 1);
        }
        ItemKind itemKind = switch (kind) {
            case FORMAT -> new ItemKind.OfFormat(formatId);
            case TYPE -> new ItemKind.OfType(tuneType, size);
            case ANY_FIXED_SET -> new ItemKind.AnyFixedSet();
            case FIXED_SET -> new ItemKind.NamedFixedSet(String.valueOf(fixedSetId));
            case TIMED -> new ItemKind.Timed(label, Duration.ofMinutes(minutes));
        };
        return new Block(itemKind, count);
    }

    public Kind getKind() {
        return kind;
    }

    public String getFormatId() {
        return formatId;
    }

    public TuneType getTuneType() {
        return tuneType;
    }

    public Integer getSize() {
        return size;
    }

    public Long getFixedSetId() {
        return fixedSetId;
    }

    public int getCount() {
        return count;
    }

    public String getLabel() {
        return label;
    }

    public Integer getMinutes() {
        return minutes;
    }
}
