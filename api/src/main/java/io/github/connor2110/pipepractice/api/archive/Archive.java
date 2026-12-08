package io.github.connor2110.pipepractice.api.archive;

import io.github.connor2110.pipepractice.api.ConflictException;
import io.github.connor2110.pipepractice.api.NotFoundException;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetEntity;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetRepository;
import io.github.connor2110.pipepractice.api.format.FormatEntity;
import io.github.connor2110.pipepractice.api.format.FormatRepository;
import io.github.connor2110.pipepractice.api.plan.SessionPlanEntity;
import io.github.connor2110.pipepractice.api.plan.SessionPlanRepository;
import io.github.connor2110.pipepractice.api.tune.TuneEntity;
import io.github.connor2110.pipepractice.api.tune.TuneRepository;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Archiving and restoring (builder note 33, Connor, 8 Dec 2026: "it's not so much deleting, more
 * archiving"; "Yes, archive everywhere"). An archived tune, fixed set, format or plan leaves the
 * lists and recommendations but is kept whole: its details, its place in sets, its plays. Restored,
 * it's back as it was. The one way to archive, for the screens and the assistant alike.
 *
 * <p>A fixed set plays without its archived tunes. So the engine never gets an empty set, a tune
 * can't be archived while it's the last one left in a set in use, as a tune couldn't be deleted;
 * and a set or format a plan uses can't be archived, as neither could be deleted.
 */
@Service
public class Archive {

    /** What can be archived. */
    public enum Kind { TUNE, FIXED_SET, FORMAT, PLAN }

    /** An archived item, for "Archived". The type is a tune's; null for anything else. */
    public record Item(Kind kind, long id, String name, TuneType type) {
    }

    /** Everything archived, by kind, each list by name. */
    public record Archived(List<Item> tunes, List<Item> fixedSets, List<Item> formats, List<Item> plans) {
    }

    private final TuneRepository tunes;
    private final FixedSetRepository sets;
    private final FormatRepository formats;
    private final SessionPlanRepository plans;

    Archive(TuneRepository tunes, FixedSetRepository sets, FormatRepository formats, SessionPlanRepository plans) {
        this.tunes = tunes;
        this.sets = sets;
        this.formats = formats;
        this.plans = plans;
    }

    @Transactional(readOnly = true)
    public Archived list() {
        return new Archived(
                tunes.findAllByArchivedTrueOrderByName().stream()
                        .map(tune -> new Item(Kind.TUNE, tune.getId(), tune.getName(), tune.getType())).toList(),
                sets.findAllByArchivedTrueOrderByName().stream()
                        .map(set -> new Item(Kind.FIXED_SET, set.getId(), set.getName(), null)).toList(),
                formats.findAllByArchivedTrueOrderByName().stream()
                        .map(format -> new Item(Kind.FORMAT, format.getId(), format.getName(), null)).toList(),
                plans.findAllByArchivedTrueOrderByName().stream()
                        .map(plan -> new Item(Kind.PLAN, plan.getId(), plan.getName(), null)).toList());
    }

    /** Archives it; archiving one already archived changes nothing. Returns its name. */
    @Transactional
    public String archive(Kind kind, long id) {
        return switch (kind) {
            case TUNE -> archiveTune(id);
            case FIXED_SET -> archiveSet(id);
            case FORMAT -> archiveFormat(id);
            case PLAN -> archivePlan(id);
        };
    }

    /** Restores it, as it was; restoring one not archived changes nothing. Returns its name. */
    @Transactional
    public String restore(Kind kind, long id) {
        return switch (kind) {
            case TUNE -> {
                TuneEntity tune = tune(id);
                tune.setArchived(false);
                yield tune.getName();
            }
            case FIXED_SET -> restoreSet(id);
            case FORMAT -> {
                FormatEntity format = format(id);
                format.setArchived(false);
                yield format.getName();
            }
            case PLAN -> {
                SessionPlanEntity plan = plan(id);
                if (plan.isArchived()) {
                    requireUsable(plan);
                    // Back at the end of the rotation: its old place may have gone to another plan.
                    plan.moveTo(plans.lastRotationOrder() + 1);
                    plan.setArchived(false);
                }
                yield plan.getName();
            }
        };
    }

    /**
     * A plan in use can't name an archived set or format: the engine refuses every request whose
     * plans name one it isn't given (drone, #115). So a plan can't be restored until they are.
     */
    private void requireUsable(SessionPlanEntity plan) {
        List<String> archived = new java.util.ArrayList<>();
        for (var block : plan.getBlocks()) {
            if (block.getFixedSetId() != null) {
                sets.findOneById(block.getFixedSetId()).filter(FixedSetEntity::isArchived)
                        .ifPresent(set -> archived.add("the fixed set " + set.getName()));
            }
            String format = block.getFormatId();
            if (format != null && format.matches("[1-9][0-9]*")) {
                formats.findOneById(Long.parseLong(format)).filter(FormatEntity::isArchived)
                        .ifPresent(own -> archived.add("the format " + own.getName()));
            }
        }
        if (!archived.isEmpty()) {
            throw new ConflictException(plan.getName() + " uses " + String.join(" and ", archived.stream().distinct().toList())
                    + ", archived: restore " + (archived.size() == 1 ? "it" : "them") + " first");
        }
    }

    private String archiveTune(long id) {
        TuneEntity tune = tune(id);
        if (tune.isArchived()) {
            return tune.getName();
        }
        Map<Long, TuneEntity> others = tunes.findAllByArchivedFalseOrderById().stream()
                .collect(Collectors.toMap(TuneEntity::getId, Function.identity()));
        List<String> lastIn = sets.containingTune(id).stream()
                .filter(set -> !set.isArchived())
                .filter(set -> set.getTuneIds().stream().allMatch(tuneId -> tuneId == id || !others.containsKey(tuneId)))
                .map(FixedSetEntity::getName)
                .toList();
        if (!lastIn.isEmpty()) {
            throw new ConflictException(tune.getName() + " is the only tune left in " + String.join(", ", lastIn)
                    + ": archive the set too, or pause the tune instead");
        }
        tune.setArchived(true);
        return tune.getName();
    }

    private String archiveSet(long id) {
        FixedSetEntity set = set(id);
        List<String> using = plans.namesUsingFixedSet(id);
        if (!set.isArchived() && !using.isEmpty()) {
            throw new ConflictException("The fixed set " + set.getName() + " is used by " + String.join(", ", using)
                    + ": take it out of those plans first");
        }
        set.setArchived(true);
        return set.getName();
    }

    private String restoreSet(long id) {
        FixedSetEntity set = set(id);
        if (!set.isArchived()) {
            return set.getName();
        }
        List<Long> inUse = tunes.findAllByArchivedFalseOrderById().stream().map(TuneEntity::getId).toList();
        if (set.getTuneIds().stream().noneMatch(inUse::contains)) {
            throw new ConflictException("Every tune in " + set.getName() + " is archived: restore one of them first");
        }
        set.setArchived(false);
        return set.getName();
    }

    private String archiveFormat(long id) {
        FormatEntity format = format(id);
        List<String> using = plans.namesUsingFormat(String.valueOf(id));
        if (!format.isArchived() && !using.isEmpty()) {
            throw new ConflictException("The format " + format.getName() + " is used by " + String.join(", ", using)
                    + ": take it out of those plans first");
        }
        format.setArchived(true);
        return format.getName();
    }

    private String archivePlan(long id) {
        SessionPlanEntity plan = plan(id);
        plan.setArchived(true);
        return plan.getName();
    }

    private TuneEntity tune(long id) {
        return tunes.findOneById(id).orElseThrow(() -> new NotFoundException("tune", id));
    }

    private FixedSetEntity set(long id) {
        return sets.findOneById(id).orElseThrow(() -> new NotFoundException("fixed set", id));
    }

    private FormatEntity format(long id) {
        return formats.findOneById(id).orElseThrow(() -> new NotFoundException("format", id));
    }

    private SessionPlanEntity plan(long id) {
        return plans.findOneById(id).orElseThrow(() -> new NotFoundException("session plan", id));
    }
}
