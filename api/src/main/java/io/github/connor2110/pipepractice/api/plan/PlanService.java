package io.github.connor2110.pipepractice.api.plan;

import io.github.connor2110.pipepractice.api.NotFoundException;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetRepository;
import io.github.connor2110.pipepractice.api.format.FormatRepository;
import io.github.connor2110.pipepractice.engine.model.Format;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Session plans, for the Plans screen and the assistant alike (PLAN.md release 6: every tool goes
 * through the same validation as the screens): the piper's ordered blocks, which rotate A, B, C,
 * A... A new plan goes at the end of the rotation. Every block is checked here, whoever asks.
 */
@Service
public class PlanService {

    /**
     * One block. Give the fields its kind needs: FORMAT a {@code format} id ("msr", or an own
     * format's number); TYPE a {@code type} and a {@code size} (default 1), one item of that many
     * tunes, so a count of more than 1 is taken as more tunes in it, at most 20 (but piobaireachd
     * are each an item of their own: size 1, and the count is how many); ANY_FIXED_SET nothing
     * more; FIXED_SET a {@code fixedSetId}; TIMED (a warm-up or the like) a {@code label} and
     * {@code minutes}. {@code count} defaults to 1.
     *
     * @param label for TIMED: the piper's name for it, at most 40 characters
     * @param minutes for TIMED: how long, 1 to 60
     */
    public record BlockBody(@NotNull PlanBlock.Kind kind, String format, TuneType type, @Positive @Max(20) Integer size,
            Long fixedSetId, @Positive @Max(20) Integer count, String label, Integer minutes) {

        public static BlockBody of(PlanBlock block) {
            return new BlockBody(block.getKind(), block.getFormatId(), block.getTuneType(), block.getSize(),
                    block.getFixedSetId(), block.getCount(), block.getLabel(), block.getMinutes());
        }
    }

    public record SessionPlanRequest(@NotBlank @Size(max = 100) String name,
            @NotEmpty @Size(max = 30) List<@Valid @NotNull BlockBody> blocks) {
    }

    /** @param rotationOrder its place in the rotation, 1 first */
    public record SessionPlanResponse(long id, String name, int rotationOrder, List<BlockBody> blocks, long version) {

        public static SessionPlanResponse of(SessionPlanEntity plan) {
            return new SessionPlanResponse(plan.getId(), plan.getName(), plan.getRotationOrder(),
                    plan.getBlocks().stream().map(BlockBody::of).toList(), plan.getVersion());
        }
    }

    /** Every plan's id, in the new rotation order. */
    public record OrderRequest(@NotEmpty List<@NotNull Long> planIds) {
    }

    /** A positive row id with no sign or leading zeros, short enough to fit a long. */
    private static final Pattern OWN_FORMAT_ID = Pattern.compile("[1-9][0-9]{0,17}");

    private final SessionPlanRepository plans;
    private final FormatRepository formats;
    private final FixedSetRepository fixedSets;
    private final EntityManager entities;

    PlanService(SessionPlanRepository plans, FormatRepository formats, FixedSetRepository fixedSets,
            EntityManager entities) {
        this.plans = plans;
        this.formats = formats;
        this.fixedSets = fixedSets;
        this.entities = entities;
    }

    /** The plans in rotation order. */
    @Transactional(readOnly = true)
    public List<SessionPlanResponse> list() {
        return plans.findAllByArchivedFalseOrderByRotationOrder().stream().map(SessionPlanResponse::of).toList();
    }

    @Transactional(readOnly = true)
    public SessionPlanResponse get(long id) {
        return SessionPlanResponse.of(find(id));
    }

    /** A new plan, checked, at the end of the rotation. */
    @Transactional
    public SessionPlanResponse add(SessionPlanRequest request) {
        return SessionPlanResponse.of(plans.save(
                new SessionPlanEntity(request.name().strip(), plans.lastRotationOrder() + 1, blocks(request))));
    }

    /** A plan's name and blocks replaced, checked; its place in the rotation kept. */
    @Transactional
    public SessionPlanResponse change(long id, SessionPlanRequest request) {
        return change(id, request, null);
    }

    /** @param expected the version the change was made from (Versions); null checks nothing */
    @Transactional
    public SessionPlanResponse change(long id, SessionPlanRequest request, Long expected) {
        SessionPlanEntity plan = find(id);
        io.github.connor2110.pipepractice.api.Versions.check(expected, plan.getVersion());
        plan.update(request.name().strip(), blocks(request));
        plans.flush();
        return SessionPlanResponse.of(plan);
    }

    /**
     * Checks a plan as adding it would, without saving anything: an IllegalArgumentException says
     * what's wrong (the assistant proposes a plan only once it passes).
     */
    @Transactional(readOnly = true)
    public void check(SessionPlanRequest request) {
        blocks(request);
    }

    /**
     * What's wrong with a plan, if anything, as {@link #check} would say it, but without throwing:
     * for a caller in a transaction of its own, which an exception thrown out of this service
     * would mark for rollback (the assistant's Undo). Caught here, inside the service, so the
     * exception never reaches the transaction.
     */
    public Optional<String> problem(SessionPlanRequest request) {
        try {
            blocks(request);
            return Optional.empty();
        } catch (IllegalArgumentException wrong) {
            return Optional.of(wrong.getMessage());
        }
    }

    @Transactional
    public void delete(long id) {
        plans.delete(find(id));
    }

    /** Reorders the rotation: the list must hold every plan's id, once. */
    @Transactional
    public List<SessionPlanResponse> reorder(OrderRequest request) {
        List<SessionPlanEntity> all = new ArrayList<>(plans.findAllByArchivedFalseOrderByRotationOrder());
        List<Long> ids = all.stream().map(SessionPlanEntity::getId).toList();
        List<SessionPlanEntity> archived = plans.findAllByArchivedTrueOrderByName();
        if (request.planIds().size() != ids.size() || !new HashSet<>(request.planIds()).equals(new HashSet<>(ids))) {
            throw new IllegalArgumentException("Give every plan's id once, in the new order: " + ids);
        }
        // Two steps, so the unique rotation order never clashes on the way.
        all.forEach(plan -> plan.moveTo(-plan.getRotationOrder()));
        archived.forEach(plan -> plan.moveTo(-plan.getRotationOrder()));
        entities.flush();
        for (int i = 0; i < request.planIds().size(); i++) {
            long planId = request.planIds().get(i);
            all.stream().filter(plan -> plan.getId() == planId).findFirst().orElseThrow().moveTo(i + 1);
        }
        for (int i = 0; i < archived.size(); i++) {
            archived.get(i).moveTo(request.planIds().size() + i + 1);
        }
        entities.flush();
        return list();
    }

    private SessionPlanEntity find(long id) {
        return plans.findOneById(id).orElseThrow(() -> new NotFoundException("session plan", id));
    }

    /** The request's blocks, checked: the right fields for each kind, and formats and sets that exist. */
    private List<PlanBlock> blocks(SessionPlanRequest request) {
        return request.blocks().stream().map(this::block).toList();
    }

    private PlanBlock block(BlockBody body) {
        int count = Objects.requireNonNullElse(body.count(), 1);
        boolean format = body.format() != null;
        boolean type = body.type() != null || body.size() != null;
        boolean set = body.fixedSetId() != null;
        boolean timed = body.label() != null || body.minutes() != null;
        if (body.kind() != PlanBlock.Kind.TIMED) {
            require(!timed, "Only a TIMED block takes a label and minutes");
        }
        return switch (body.kind()) {
            case FORMAT -> {
                require(format && !type && !set, "A FORMAT block needs a format, and nothing else");
                require(isFormat(body.format()), "No format with id " + body.format());
                yield new PlanBlock(PlanBlock.Kind.FORMAT, body.format(), null, null, null, count);
            }
            case TYPE -> {
                require(body.type() != null && !format && !set, "A TYPE block needs a type (and a size), nothing else");
                // Several tunes of one type are one item (docs/PLAN.md section 9): "2 sets of 3" is 6.
                // Piobaireachd are the exception: each is an item of its own, so a short night can
                // drop the second and keep the first (section 5, rule 4).
                int tunes = Objects.requireNonNullElse(body.size(), 1) * count;
                require(tunes <= 20, "A TYPE block takes at most 20 tunes");
                yield body.type() == TuneType.PIOBAIREACHD
                        ? new PlanBlock(PlanBlock.Kind.TYPE, null, body.type(), 1, null, tunes)
                        : new PlanBlock(PlanBlock.Kind.TYPE, null, body.type(), tunes, null, 1);
            }
            case ANY_FIXED_SET -> {
                require(!format && !type && !set, "An ANY_FIXED_SET block takes only a count");
                yield new PlanBlock(PlanBlock.Kind.ANY_FIXED_SET, null, null, null, null, count);
            }
            case FIXED_SET -> {
                require(set && !format && !type, "A FIXED_SET block needs a fixedSetId, and nothing else");
                var named = fixedSets.findOneById(body.fixedSetId());
                require(named.isPresent(), "No fixed set with id " + body.fixedSetId());
                require(!named.get().isArchived(), "The fixed set " + named.get().getName()
                        + " is archived: restore it from Archived first");
                yield new PlanBlock(PlanBlock.Kind.FIXED_SET, null, null, null, body.fixedSetId(), count);
            }
            case TIMED -> {
                require(!format && !type && !set, "A TIMED block takes a label and minutes, and nothing else");
                require(body.minutes() != null, "A TIMED block needs minutes, 1 to 60");
                // The engine's own checks: a name of 1 to 40 characters, and at most an hour.
                ItemKind.Timed checked = new ItemKind.Timed(body.label(), Duration.ofMinutes(body.minutes()));
                yield new PlanBlock(PlanBlock.Kind.TIMED, null, null, null, null, count, checked.label(), body.minutes());
            }
        };
    }

    /**
     * A built-in format's id, or an own format's id exactly as the engine writes it (its row id,
     * with no sign or leading zeros). The id is stored as given, so "007" for format 7 would never
     * match the engine's "7".
     */
    private boolean isFormat(String id) {
        if (Format.BUILT_IN.stream().anyMatch(format -> format.id().equals(id))) {
            return true;
        }
        // An archived format can't go in a plan: it isn't one the engine is given.
        return OWN_FORMAT_ID.matcher(id).matches()
                && formats.findOneById(Long.parseLong(id)).filter(own -> !own.isArchived()).isPresent();
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
