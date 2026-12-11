package io.github.connor2110.pipepractice.api.assistant;

import io.github.connor2110.pipepractice.api.ConflictException;
import io.github.connor2110.pipepractice.api.archive.Archive;
import io.github.connor2110.pipepractice.api.assistant.PiperChanges.Change;
import io.github.connor2110.pipepractice.api.assistant.PiperChanges.Line;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetEntity;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetRepository;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetService;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetService.FixedSetRequest;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetService.FixedSetResponse;
import io.github.connor2110.pipepractice.api.format.FormatEntity;
import io.github.connor2110.pipepractice.api.format.FormatRepository;
import io.github.connor2110.pipepractice.api.format.FormatService;
import io.github.connor2110.pipepractice.api.format.FormatService.FormatRequest;
import io.github.connor2110.pipepractice.api.format.FormatService.FormatResponse;
import io.github.connor2110.pipepractice.api.plan.SessionPlanRepository;
import io.github.connor2110.pipepractice.api.tune.TuneEntity;
import io.github.connor2110.pipepractice.api.tune.TuneRepository;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Fixed sets and formats through the assistant (builder note 33): making them and changing them
 * (name, tunes or slots and their order, a set's rotation), several in one proposal, through the
 * same services and checks as the screens, with Undo. Undo of one the yes made archives it, as
 * nothing is deleted; one the piper has changed since is left.
 */
@Service
public class SetFormatChanges {

    static final String FIXED_SETS = "FIXED_SETS";
    static final String FORMATS = "FORMATS";

    static boolean handles(String kind) {
        return kind.equals(FIXED_SETS) || kind.equals(FORMATS);
    }

    /** A set to make ({@code setId} null) or change to this, with it as it was. */
    public record SetEdit(Long setId, FixedSetRequest request, FixedSetResponse before) {
    }

    /** A set the yes saved, and as it was before (null if made). */
    record SetMade(long id, FixedSetResponse after, FixedSetResponse before) {
    }

    public record FormatEdit(Long formatId, FormatRequest request, FormatResponse before) {
    }

    record FormatMade(long id, FormatResponse after, FormatResponse before) {
    }

    private final PiperChanges shared;
    private final FixedSetService setService;
    private final FixedSetRepository sets;
    private final FormatService formatService;
    private final FormatRepository formats;
    private final TuneRepository tunes;
    private final SessionPlanRepository plans;
    private final Archive archive;
    private final Validator validator;
    private final ObjectMapper json;

    SetFormatChanges(PiperChanges shared, FixedSetService setService, FixedSetRepository sets, FormatService formatService,
            FormatRepository formats, TuneRepository tunes, SessionPlanRepository plans, Archive archive,
            Validator validator, ObjectMapper json) {
        this.shared = shared;
        this.setService = setService;
        this.sets = sets;
        this.formatService = formatService;
        this.formats = formats;
        this.tunes = tunes;
        this.plans = plans;
        this.archive = archive;
        this.validator = validator;
        this.json = json;
    }

    // Fixed sets.

    /** Proposes these sets, each made or changed whole; tried first, as the screens' saves would be. */
    public Proposals.Proposal proposeSets(List<SetEdit> asked) {
        if (asked.isEmpty() || asked.size() > 20) {
            throw new IllegalArgumentException("Give between 1 and 20 sets");
        }
        List<SetEdit> edits = new ArrayList<>();
        List<Line> lines = new ArrayList<>();
        for (SetEdit edit : asked) {
            check(edit.request());
            FixedSetResponse before = null;
            if (edit.setId() != null) {
                FixedSetEntity row = sets.findOneById(edit.setId()).filter(set -> !set.isArchived())
                        .orElseThrow(() -> new IllegalArgumentException("No fixed set with id " + edit.setId()
                                + " (list_fixed_sets)"));
                before = setService.get(row.getId());
                if (same(before, edit.request())) {
                    continue;
                }
            }
            edits.add(new SetEdit(edit.setId(), edit.request(), before));
            lines.add(new Line(edit.request().name().strip(), before == null ? "New" : describe(before.name(),
                    before.tuneIds(), before.inRotation()), describe(null, edit.request().tuneIds(),
                    edit.request().inRotation() == null || edit.request().inRotation())));
        }
        if (edits.isEmpty()) {
            throw new IllegalArgumentException("Those sets are like that already");
        }
        shared.tryOut(() -> save(edits)).ifPresent(refused -> {
            throw new IllegalArgumentException(refused);
        });
        return shared.save(FIXED_SETS, edits, new Change("Fixed sets", "Save " + edits.size()
                + (edits.size() == 1 ? " set" : " sets"), lines));
    }

    private List<SetMade> save(List<SetEdit> edits) {
        List<SetMade> made = new ArrayList<>();
        for (SetEdit edit : edits) {
            if (edit.setId() == null) {
                FixedSetResponse added = setService.add(edit.request());
                made.add(new SetMade(added.id(), added, null));
            } else {
                if (!same(setService.get(edit.setId()), edit.before()) || sets.findOneById(edit.setId()).orElseThrow().isArchived()) {
                    // Changed since it was proposed (on another device, say): nothing done (builder note 50).
                    throw new ConflictException(io.github.connor2110.pipepractice.api.Versions.CHANGED);
                }
                made.add(new SetMade(edit.setId(), setService.change(edit.setId(), edit.request()), edit.before()));
            }
        }
        return made;
    }

    private static boolean same(FixedSetResponse set, FixedSetRequest request) {
        return set.name().equals(request.name().strip()) && set.tuneIds().equals(request.tuneIds())
                && (request.inRotation() == null || set.inRotation() == request.inRotation());
    }

    private static boolean same(FixedSetResponse now, FixedSetResponse then) {
        return now.name().equals(then.name()) && now.tuneIds().equals(then.tuneIds()) && now.inRotation() == then.inRotation();
    }

    /** "Reel A, Jig B" with "(paused)" for a set out of rotation, and its name if it's changing. */
    private String describe(String name, List<Long> tuneIds, boolean inRotation) {
        Map<Long, String> names = tunes.findAllById(tuneIds).stream()
                .collect(Collectors.toMap(TuneEntity::getId, TuneEntity::getName));
        String list = tuneIds.stream().map(id -> names.getOrDefault(id, "a tune")).collect(Collectors.joining(", "));
        return (name == null ? "" : name + ": ") + list + (inRotation ? "" : " (paused)");
    }

    // Formats.

    /** Proposes these formats, each made or changed whole. Built-in formats can't be changed. */
    public Proposals.Proposal proposeFormats(List<FormatEdit> asked) {
        if (asked.isEmpty() || asked.size() > 20) {
            throw new IllegalArgumentException("Give between 1 and 20 formats");
        }
        List<FormatEdit> edits = new ArrayList<>();
        List<Line> lines = new ArrayList<>();
        for (FormatEdit edit : asked) {
            check(edit.request());
            FormatResponse before = null;
            if (edit.formatId() != null) {
                FormatEntity row = formats.findOneById(edit.formatId()).filter(format -> !format.isArchived())
                        .orElseThrow(() -> new IllegalArgumentException("No format of the piper's own with id "
                                + edit.formatId() + " (list_formats; the built-in ones can't be changed)"));
                before = formatService.get(row.getId());
                if (before.name().equals(edit.request().name().strip()) && before.slots().equals(edit.request().slots())) {
                    continue;
                }
            }
            edits.add(new FormatEdit(edit.formatId(), edit.request(), before));
            lines.add(new Line(edit.request().name().strip(), before == null ? "New" : slots(before.name(), before.slots()),
                    slots(null, edit.request().slots())));
        }
        if (edits.isEmpty()) {
            throw new IllegalArgumentException("Those formats are like that already");
        }
        shared.tryOut(() -> saveFormats(edits)).ifPresent(refused -> {
            throw new IllegalArgumentException(refused);
        });
        return shared.save(FORMATS, edits, new Change("Formats", "Save " + edits.size()
                + (edits.size() == 1 ? " format" : " formats"), lines));
    }

    private List<FormatMade> saveFormats(List<FormatEdit> edits) {
        List<FormatMade> made = new ArrayList<>();
        for (FormatEdit edit : edits) {
            if (edit.formatId() == null) {
                FormatResponse added = formatService.add(edit.request());
                made.add(new FormatMade(Long.parseLong(added.id()), added, null));
            } else {
                FormatResponse now = formatService.get(edit.formatId());
                if (!now.equals(edit.before()) || formats.findOneById(edit.formatId()).orElseThrow().isArchived()) {
                    throw new ConflictException(io.github.connor2110.pipepractice.api.Versions.CHANGED);
                }
                made.add(new FormatMade(edit.formatId(), formatService.change(edit.formatId(), edit.request()), edit.before()));
            }
        }
        return made;
    }

    private static String slots(String name, List<TuneType> slots) {
        return (name == null ? "" : name + ": ") + slots.stream().map(TuneType::displayName).collect(Collectors.joining(", "));
    }

    private <T> void check(T request) {
        Set<ConstraintViolation<T>> wrong = validator.validate(request);
        if (!wrong.isEmpty()) {
            throw new IllegalArgumentException(wrong.stream()
                    .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
                    .sorted().collect(Collectors.joining("; ")));
        }
    }

    // Applying and undoing.

    Proposals.Done apply(ProposalEntity proposal) {
        if (proposal.getKind().equals(FIXED_SETS)) {
            List<SetMade> made = save(json.readValue(proposal.getPayload(), new TypeReference<List<SetEdit>>() { }));
            proposal.applied(json.writeValueAsString(made));
            return new Proposals.Done("Saved " + made.size() + (made.size() == 1 ? " set." : " sets."), made.size(), List.of());
        }
        List<FormatMade> made = saveFormats(json.readValue(proposal.getPayload(), new TypeReference<List<FormatEdit>>() { }));
        proposal.applied(json.writeValueAsString(made));
        return new Proposals.Done("Saved " + made.size() + (made.size() == 1 ? " format." : " formats."), made.size(),
                List.of());
    }

    /**
     * Puts back each the yes changed, and archives each it made, while it's still as the yes left
     * it. One the piper has changed since, or that a plan now uses, is theirs, and left.
     */
    Proposals.Done undo(ProposalEntity proposal) {
        int back = 0;
        int kept = 0;
        if (proposal.getKind().equals(FIXED_SETS)) {
            for (SetMade made : json.readValue(proposal.getMade(), new TypeReference<List<SetMade>>() { })) {
                Optional<FixedSetEntity> row = sets.findOneById(made.id());
                boolean asLeft = row.isPresent() && !row.get().isArchived() && same(setService.get(made.id()), made.after());
                if (!asLeft || (made.before() == null && !plans.namesUsingFixedSet(made.id()).isEmpty())) {
                    kept++;
                } else if (made.before() == null) {
                    archive.archive(Archive.Kind.FIXED_SET, made.id());
                    back++;
                } else {
                    setService.change(made.id(), new FixedSetRequest(made.before().name(), made.before().tuneIds(),
                            made.before().inRotation()));
                    back++;
                }
            }
        } else {
            for (FormatMade made : json.readValue(proposal.getMade(), new TypeReference<List<FormatMade>>() { })) {
                Optional<FormatEntity> row = formats.findOneById(made.id());
                boolean asLeft = row.isPresent() && !row.get().isArchived() && formatService.get(made.id()).equals(made.after());
                if (!asLeft || (made.before() == null && !plans.namesUsingFormat(String.valueOf(made.id())).isEmpty())) {
                    kept++;
                } else if (made.before() == null) {
                    archive.archive(Archive.Kind.FORMAT, made.id());
                    back++;
                } else {
                    formatService.change(made.id(), new FormatRequest(made.before().name(), made.before().slots()));
                    back++;
                }
            }
        }
        proposal.undone();
        String what = proposal.getKind().equals(FIXED_SETS) ? "set" : "format";
        return new Proposals.Done("Took back " + back + " " + what + (back == 1 ? "" : "s")
                + (back > 0 ? " (any it made are in Archived)." : ".")
                + (kept == 0 ? "" : " " + kept + " left as you've used or changed " + (kept == 1 ? "it" : "them") + " since."),
                back, List.of());
    }
}
