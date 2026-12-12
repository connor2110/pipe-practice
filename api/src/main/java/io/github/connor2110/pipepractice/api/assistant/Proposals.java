package io.github.connor2110.pipepractice.api.assistant;

import io.github.connor2110.pipepractice.api.ConflictException;
import io.github.connor2110.pipepractice.api.NotFoundException;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetRepository;
import io.github.connor2110.pipepractice.api.name.TuneNames;
import io.github.connor2110.pipepractice.api.name.UnlistedTuneNames;
import io.github.connor2110.pipepractice.api.session.PracticeSessionRepository;
import io.github.connor2110.pipepractice.api.tune.TuneEntity;
import io.github.connor2110.pipepractice.api.plan.PlanService;
import io.github.connor2110.pipepractice.api.plan.PlanService.SessionPlanRequest;
import io.github.connor2110.pipepractice.api.plan.PlanService.SessionPlanResponse;
import io.github.connor2110.pipepractice.api.tune.TuneRepository;
import io.github.connor2110.pipepractice.api.tune.TuneRequest;
import io.github.connor2110.pipepractice.api.tune.TuneResponse;
import io.github.connor2110.pipepractice.api.tune.TuneService;
import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * The assistant's proposals (DESIGN.md, "Locking it down": every change is confirmed). Proposing
 * saves nothing of the piper's: it keeps what would be done. Applying, when the piper says yes, is
 * Birl's own code through the same services and checks as the screens, as the signed-in piper,
 * and notes what it made, so Undo can take it back. Nothing here deletes anything the piper made
 * themselves, or has made their own since (played, put in a set, or changed).
 */
@Service
public class Proposals {

    static final String ADD_TUNES = "ADD_TUNES";
    static final String ADD_PLAN = "ADD_PLAN";
    static final String CHANGE_PLAN = "CHANGE_PLAN";
    static final String SET_ROTATION = "SET_ROTATION";
    static final String CHANGE_TUNES = "CHANGE_TUNES";

    /** At most this many tunes in one list. */
    static final int MAX_TUNES = 300;

    /** The shortest tune name: anything shorter is a placeholder, not a tune. */
    static final int MIN_NAME = 3;

    /**
     * A tune as the assistant read it from the piper's list.
     *
     * @param typeFromList the piper's list gives the type (a heading, a column, a word by the name)
     * @param typeFromPiper the piper said the type in the chat: final, over the catalogue too
     */
    public record Read(String name, String type, boolean typeFromList, boolean typeFromPiper) {

        public Read(String name, String type, boolean typeFromList) {
            this(name, type, typeFromList, false);
        }
    }

    /**
     * A proposal as the app shows it (DESIGN.md, "Import preview", "Plan preview" and "A change that
     * needs a yes"): the tunes to add, the plan to add or change, or tunes to pause or unpause (one
     * of the three, by kind).
     */
    public record Proposal(UUID id, String kind, TuneImport tunes, PlanProposal plan, RotationProposal rotation,
            TuneChanges changes, PiperChanges.Change change, TonightChanges.TonightAsk tonight,
            DateChanges.DatesProposal dates) {

        public Proposal(UUID id, String kind, TuneImport tunes, PlanProposal plan, RotationProposal rotation,
                TuneChanges changes, PiperChanges.Change change, TonightChanges.TonightAsk tonight) {
            this(id, kind, tunes, plan, rotation, changes, change, tonight, null);
        }

        public Proposal(UUID id, String kind, TuneImport tunes, PlanProposal plan, RotationProposal rotation,
                TuneChanges changes, PiperChanges.Change change) {
            this(id, kind, tunes, plan, rotation, changes, change, null);
        }

        public Proposal(UUID id, String kind, TuneImport tunes, PlanProposal plan, RotationProposal rotation) {
            this(id, kind, tunes, plan, rotation, null, null, null);
        }

        public Proposal(UUID id, String kind, TuneImport tunes, PlanProposal plan, RotationProposal rotation,
                TuneChanges changes) {
            this(id, kind, tunes, plan, rotation, changes, null, null);
        }
    }

    /**
     * A change to one of the piper's tunes: its name and type before, and after.
     *
     * @param version the tune's when proposed (Versions); null in a proposal from before versions
     */
    public record TuneChange(long id, String nameBefore, TuneType typeBefore, String name, TuneType type, Long version) {
    }

    /** Changes to tunes the piper has (builder note 32): their names and types, before and after. */
    public record TuneChanges(List<TuneChange> tunes) {
    }

    /** A tune to pause or unpause, by id, with its name for the piper to read. */
    public record RotationTune(long id, String name, Long version) {
    }

    /**
     * Tunes to pause ({@code inRotation} false) or unpause (true), named; and any the piper named
     * that are that way already, which nothing changes.
     */
    public record RotationProposal(boolean inRotation, List<RotationTune> tunes, List<String> alreadySo) {
    }

    /**
     * A plan to add (no {@code planId}) or to change (with the plan as it is now, {@code before},
     * which Undo puts back).
     */
    public record PlanProposal(Long planId, SessionPlanRequest plan, SessionPlanResponse before, Integer roughSeconds) {

        public PlanProposal(Long planId, SessionPlanRequest plan, SessionPlanResponse before) {
            this(planId, plan, before, null);
        }
    }

    /**
     * A plan applying saved ({@code saved}) and, for a change, the plan just before it
     * ({@code before}, as it was when the piper said yes, not when Claude proposed the change).
     * Undo puts that back, and only while the plan is still as applying left it.
     */
    record PlanMade(SessionPlanResponse saved, SessionPlanResponse before) {
    }

    /** A tune applying added, as it was then: Undo takes it back only if it's still so. */
    record Made(long id, String name, TuneType type) {
    }

    /** What applying did, in one line, with what was left for the piper. */
    public record Done(String text, int added, List<String> left) {
    }

    private final ProposalRepository proposals;
    private final TuneService tunes;
    private final TuneRepository stored;
    private final FixedSetRepository fixedSets;
    private final PracticeSessionRepository sessions;
    private final PlanService plans;
    private final UnlistedTuneNames catalogue;
    private final ObjectMapper json;
    private final PiperChanges more;
    private final PlanLength planLength;
    private final SetFormatChanges setsAndFormats;
    private final LogChanges logChanges;
    private final TonightChanges tonight;
    private final DateChanges dates;

    Proposals(ProposalRepository proposals, TuneService tunes, TuneRepository stored, FixedSetRepository fixedSets,
            PracticeSessionRepository sessions, PlanService plans, UnlistedTuneNames catalogue, ObjectMapper json,
            PlanLength planLength, PiperChanges more, SetFormatChanges setsAndFormats, LogChanges logChanges, TonightChanges tonight,
            DateChanges dates) {
        this.more = more;
        this.dates = dates;
        this.planLength = planLength;
        this.tonight = tonight;
        this.logChanges = logChanges;
        this.setsAndFormats = setsAndFormats;
        this.proposals = proposals;
        this.tunes = tunes;
        this.stored = stored;
        this.fixedSets = fixedSets;
        this.sessions = sessions;
        this.plans = plans;
        this.catalogue = catalogue;
        this.json = json;
    }

    /**
     * Proposes adding these tunes, each placed by Birl, not by the model: the catalogue's spelling
     * and type when the catalogue has the name (one type there wins over anything else; two leave
     * it for the piper); else the type the piper's list gave, if it gave one; else none, for the
     * piper to choose. Names the piper already has are left out, and named. Nothing is added yet.
     */
    @Transactional
    public Proposal proposeTunes(List<Read> read) {
        if (read.size() > MAX_TUNES) {
            throw new IllegalArgumentException("At most " + MAX_TUNES + " tunes at once");
        }
        Set<String> have = new HashSet<>();
        for (TuneResponse tune : tunes.list()) {
            have.add(key(tune.name()));
        }
        Set<String> seen = new HashSet<>();
        List<TuneImport.Tune> toAdd = new ArrayList<>();
        List<String> alreadyHave = new ArrayList<>();
        for (Read tune : read) {
            String name = tune.name() == null ? "" : tune.name().strip();
            if (name.isEmpty() || name.length() > 200) {
                continue;
            }
            // Haiku once sent a trial proposal for a tune called "x" (the model test): refused, so
            // the piper never sees a junk proposal to decline.
            if (name.length() < MIN_NAME) {
                throw new IllegalArgumentException("\"" + name + "\" isn't a tune name. Propose only the tunes in the "
                        + "piper's list, all in one proposal, and never a trial or placeholder.");
            }
            TuneImport.Tune placed = place(name, typeOf(tune.type()), tune.typeFromList(), tune.typeFromPiper());
            if (!seen.add(key(placed.name()))) {
                continue;
            }
            if (have.contains(key(placed.name()))) {
                alreadyHave.add(placed.name());
            } else {
                toAdd.add(placed);
            }
        }
        TuneImport preview = new TuneImport(List.copyOf(toAdd), List.copyOf(alreadyHave));
        ProposalEntity saved = proposals.save(new ProposalEntity(ADD_TUNES, json.writeValueAsString(preview),
                "adding " + count(toAdd.size()) + ": " + names(toAdd.stream().map(TuneImport.Tune::name).toList())));
        return new Proposal(saved.getId(), ADD_TUNES, preview, null, null);
    }

    /**
     * Proposes a new plan, checked first exactly as the Plans screen checks one (PlanService): a
     * plan that wouldn't save is an IllegalArgumentException for Claude to fix, never a proposal.
     */
    @Transactional
    public Proposal proposePlan(SessionPlanRequest plan) {
        plans.check(plan);
        PlanProposal preview = new PlanProposal(null, plan, null, planLength.seconds(plan.blocks()));
        ProposalEntity saved = proposals.save(new ProposalEntity(ADD_PLAN, json.writeValueAsString(preview),
                "a new plan, " + plan.name()));
        return new Proposal(saved.getId(), ADD_PLAN, null, preview, null);
    }

    /** Proposes a change to one of the piper's plans, checked the same way, keeping it as it is for Undo. */
    @Transactional
    public Proposal proposePlanChange(long planId, SessionPlanRequest plan) {
        SessionPlanResponse before = plans.get(planId);
        plans.check(plan);
        PlanProposal preview = new PlanProposal(planId, plan, before, planLength.seconds(plan.blocks()));
        ProposalEntity saved = proposals.save(new ProposalEntity(CHANGE_PLAN, json.writeValueAsString(preview),
                "changing the plan " + before.name()));
        return new Proposal(saved.getId(), CHANGE_PLAN, null, preview, null);
    }

    /**
     * Proposes pausing or unpausing these tunes (DESIGN.md, "A change that needs a yes"). Each must
     * be one of the piper's; a tune already that way is named, not changed. A paused tune stays in
     * the repertoire, and Birl doesn't bring it up until it's unpaused.
     */
    @Transactional
    public Proposal proposeRotation(List<Long> ids, boolean inRotation) {
        if (ids.isEmpty() || ids.size() > MAX_TUNES) {
            throw new IllegalArgumentException("Give between 1 and " + MAX_TUNES + " tune ids");
        }
        List<RotationTune> change = new ArrayList<>();
        List<String> already = new ArrayList<>();
        for (long tuneId : new java.util.LinkedHashSet<>(ids)) {
            TuneEntity tune = stored.findOneById(tuneId)
                    .orElseThrow(() -> new IllegalArgumentException("No tune with id " + tuneId + " (see list_tunes)"));
            if (tune.isInRotation() == inRotation) {
                already.add(tune.getName());
            } else {
                change.add(new RotationTune(tuneId, tune.getName(), tune.getVersion()));
            }
        }
        if (change.isEmpty()) {
            throw new IllegalArgumentException("Those tunes are " + (inRotation ? "in rotation" : "paused")
                    + " already: nothing to change");
        }
        RotationProposal preview = new RotationProposal(inRotation, List.copyOf(change), List.copyOf(already));
        ProposalEntity saved = proposals.save(new ProposalEntity(SET_ROTATION, json.writeValueAsString(preview),
                (inRotation ? "unpausing " : "pausing ") + count(change.size()) + ": "
                        + names(change.stream().map(RotationTune::name).toList())));
        return new Proposal(saved.getId(), SET_ROTATION, null, null, preview);
    }

    /**
     * Proposes changing the name or type of tunes the piper already has (builder note 32): each
     * must be theirs, and change something. A tune with a new type moves to that type's blocks in
     * plans; fixed sets hold it by itself, whatever its type, so they're unchanged.
     */
    @Transactional
    public Proposal proposeTuneChanges(List<TuneChange> asked) {
        if (asked.isEmpty() || asked.size() > MAX_TUNES) {
            throw new IllegalArgumentException("Give between 1 and " + MAX_TUNES + " tunes to change");
        }
        List<TuneChange> changes = new ArrayList<>();
        for (TuneChange change : asked) {
            TuneEntity tune = stored.findOneById(change.id())
                    .orElseThrow(() -> new IllegalArgumentException("No tune with id " + change.id() + " (see list_tunes)"));
            String name = change.name() == null || change.name().isBlank() ? tune.getName() : change.name().strip();
            TuneType type = change.type() == null ? tune.getType() : change.type();
            if (name.length() < MIN_NAME || name.length() > 200) {
                throw new IllegalArgumentException("\"" + name + "\" isn't a tune name");
            }
            if (!name.equals(tune.getName()) || type != tune.getType()) {
                changes.add(new TuneChange(tune.getId(), tune.getName(), tune.getType(), name, type, tune.getVersion()));
            }
        }
        if (changes.isEmpty()) {
            throw new IllegalArgumentException("Those tunes already have those names and types: nothing to change");
        }
        TuneChanges preview = new TuneChanges(List.copyOf(changes));
        ProposalEntity saved = proposals.save(new ProposalEntity(CHANGE_TUNES, json.writeValueAsString(preview),
                "changing " + count(changes.size()) + ": " + names(changes.stream()
                        .map(one -> one.nameBefore() + (one.name().equals(one.nameBefore()) ? "" : " to " + one.name())
                                + (one.type() == one.typeBefore() ? "" : " (" + one.typeBefore().displayName() + " to "
                                        + one.type().displayName() + ")"))
                        .toList())));
        return new Proposal(saved.getId(), CHANGE_TUNES, null, null, null, preview);
    }

    /**
     * Places a tune (builder note 32, Connor, 8 Dec 2026: "the agent should suggest from the
     * catalogue and then get the user to confirm what they want"). The piper's own word, said in
     * the chat, is final. Otherwise the catalogue's type, when the list agrees or says nothing; when
     * the list gives another, the piper picks between the two (CHOOSE), never Birl silently.
     */
    private TuneImport.Tune place(String name, TuneType given, boolean fromList, boolean fromPiper) {
        List<TuneNames.Suggestion> known = catalogue.matching(name);
        String spelt = known.isEmpty() ? name : spelling(name, known.getFirst().name());
        if (fromPiper && given != null) {
            return new TuneImport.Tune(spelt, given, TuneImport.Source.PIPER);
        }
        boolean listSays = fromList && given != null;
        if (known.size() == 1) {
            TuneType catalogueType = known.getFirst().type();
            if (listSays && given != catalogueType) {
                return new TuneImport.Tune(spelt, null, TuneImport.Source.CHOOSE, List.of(
                        new TuneImport.Choice(given, "LIST"), new TuneImport.Choice(catalogueType, "CATALOGUE")));
            }
            return new TuneImport.Tune(spelt, catalogueType, TuneImport.Source.CATALOGUE);
        }
        if (known.size() > 1) {
            // The catalogue has it under two types or more: the list may say which.
            if (listSays && known.stream().anyMatch(entry -> entry.type() == given)) {
                return new TuneImport.Tune(spelt, given, TuneImport.Source.CATALOGUE);
            }
            List<TuneImport.Choice> choices = new ArrayList<>();
            if (listSays) {
                choices.add(new TuneImport.Choice(given, "LIST"));
            }
            known.stream().map(TuneNames.Suggestion::type).distinct().sorted()
                    .forEach(type -> choices.add(new TuneImport.Choice(type, "CATALOGUE")));
            return new TuneImport.Tune(spelt, null, listSays ? TuneImport.Source.CHOOSE : TuneImport.Source.UNKNOWN,
                    List.copyOf(choices));
        }
        if (fromList && given != null) {
            return new TuneImport.Tune(name, given, TuneImport.Source.LIST);
        }
        return new TuneImport.Tune(name, null, TuneImport.Source.UNKNOWN);
    }

    private static TuneType typeOf(String code) {
        if (code == null) {
            return null;
        }
        try {
            return TuneType.valueOf(code);
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    /**
     * Adds the proposal's tunes, as the piper confirmed it: each with its type, or the one the
     * piper chose for it ({@code chosen}, by name); a tune with neither is left out and named.
     */
    @Transactional
    public Done apply(UUID id, Map<String, TuneType> chosen) {
        return apply(id, chosen, null);
    }

    /**
     * @param chosen the types the piper picked for tunes that needed one (a card of tunes)
     * @param ticked the dates the piper left ticked, by their places on a card of dates; null for
     *     the card as proposed
     */
    @Transactional
    public Done apply(UUID id, Map<String, TuneType> chosen, java.util.Set<Integer> ticked) {
        ProposalEntity proposal = find(id);
        if (proposal.isApplied()) {
            throw new ConflictException("That's already done");
        }
        if (DateChanges.handles(proposal.getKind())) {
            return dates.apply(proposal, ticked);
        }
        if (PiperChanges.handles(proposal.getKind())) {
            return more.apply(proposal);
        }
        if (SetFormatChanges.handles(proposal.getKind())) {
            return setsAndFormats.apply(proposal);
        }
        if (LogChanges.handles(proposal.getKind())) {
            return logChanges.apply(proposal);
        }
        if (TonightChanges.handles(proposal.getKind())) {
            return tonight.apply(proposal);
        }
        if (proposal.getKind().equals(SET_ROTATION)) {
            return applyRotation(proposal);
        }
        if (proposal.getKind().equals(CHANGE_TUNES)) {
            return applyTuneChanges(proposal);
        }
        if (!proposal.getKind().equals(ADD_TUNES)) {
            return applyPlan(proposal);
        }
        TuneImport preview = json.readValue(proposal.getPayload(), TuneImport.class);
        List<Made> added = new ArrayList<>();
        List<String> left = new ArrayList<>();
        for (TuneImport.Tune tune : preview.tunes()) {
            TuneType type = tune.type() != null ? tune.type() : chosen.get(tune.name());
            if (type == null) {
                left.add(tune.name());
                continue;
            }
            PiobaireachdLength size = type == TuneType.PIOBAIREACHD ? PiobaireachdLength.MEDIUM : null;
            TuneResponse made = tunes.add(new TuneRequest(tune.name(), type, null, size, null, null, null, null, null));
            added.add(new Made(made.id(), made.name(), made.type()));
        }
        proposal.applied(json.writeValueAsString(added));
        String text = "Added " + count(added.size()) + "."
                + (left.isEmpty() ? "" : " " + left.size() + " still need" + (left.size() == 1 ? "s" : "") + " a type.");
        return new Done(text, added.size(), left);
    }

    /**
     * Pauses or unpauses the tunes, each as it is now: one deleted since is passed over, and one
     * already that way isn't counted. Notes which it changed, for Undo.
     */
    private Done applyRotation(ProposalEntity proposal) {
        RotationProposal preview = json.readValue(proposal.getPayload(), RotationProposal.class);
        for (RotationTune tune : preview.tunes()) {
            unchangedSince(tune.id(), tune.version());
        }
        List<Long> changed = new ArrayList<>();
        for (RotationTune tune : preview.tunes()) {
            Optional<TuneEntity> now = stored.findOneById(tune.id());
            if (now.isPresent() && now.get().isInRotation() != preview.inRotation()) {
                tunes.setInRotation(tune.id(), preview.inRotation());
                changed.add(tune.id());
            }
        }
        proposal.applied(json.writeValueAsString(changed));
        String text = preview.inRotation() ? "Put " + count(changed.size()) + " back in rotation."
                : "Paused " + count(changed.size()) + ".";
        return new Done(text, changed.size(), List.of());
    }

    /**
     * Takes a pause or unpause back: each tune it changed goes back, unless the piper has changed
     * it again since (or deleted it), which is theirs, and left.
     */
    private Done undoRotation(ProposalEntity proposal) {
        RotationProposal preview = json.readValue(proposal.getPayload(), RotationProposal.class);
        List<Long> changed = json.readValue(proposal.getMade(), new TypeReference<List<Long>>() { });
        int back = 0;
        int kept = 0;
        for (long tuneId : changed) {
            Optional<TuneEntity> now = stored.findOneById(tuneId);
            if (now.isPresent() && now.get().isInRotation() == preview.inRotation()) {
                tunes.setInRotation(tuneId, !preview.inRotation());
                back++;
            } else {
                kept++;
            }
        }
        proposal.undone();
        String text = (preview.inRotation() ? "Paused " + count(back) + " again." : "Put " + count(back) + " back in rotation.")
                + (kept == 0 ? "" : " " + kept + " left as " + (kept == 1 ? "it is" : "they are")
                        + ", as you've changed " + (kept == 1 ? "it" : "them") + " since.");
        return new Done(text, back, List.of());
    }

    /** The tunes as they are now, and as each was just before: what Undo puts back. */
    record ChangedTune(TuneChange change, TuneResponse before) {
    }

    /**
     * Changes each tune that's still as the proposal found it: one changed or deleted since is
     * passed over. Notes each as it was, for Undo.
     */
    private Done applyTuneChanges(ProposalEntity proposal) {
        TuneChanges preview = json.readValue(proposal.getPayload(), TuneChanges.class);
        for (TuneChange change : preview.tunes()) {
            unchangedSince(change.id(), change.version());
        }
        List<ChangedTune> done = new ArrayList<>();
        for (TuneChange change : preview.tunes()) {
            Optional<TuneEntity> now = stored.findOneById(change.id());
            if (now.isPresent() && now.get().getName().equals(change.nameBefore()) && now.get().getType() == change.typeBefore()) {
                TuneResponse before = tunes.get(change.id());
                tunes.rename(change.id(), change.name(), change.type());
                done.add(new ChangedTune(change, before));
            }
        }
        proposal.applied(json.writeValueAsString(done));
        return new Done("Changed " + count(done.size()) + ".", done.size(), List.of());
    }

    /** Puts each changed tune back as it was, unless the piper has changed it again since. */
    private Done undoTuneChanges(ProposalEntity proposal) {
        List<ChangedTune> done = json.readValue(proposal.getMade(), new TypeReference<List<ChangedTune>>() { });
        int back = 0;
        int kept = 0;
        for (ChangedTune changed : done) {
            Optional<TuneEntity> now = stored.findOneById(changed.change().id());
            if (now.isPresent() && now.get().getName().equals(changed.change().name())
                    && now.get().getType() == changed.change().type()) {
                tunes.restore(changed.before());
                back++;
            } else {
                kept++;
            }
        }
        proposal.undone();
        String text = "Put " + count(back) + " back as " + (back == 1 ? "it was." : "they were.")
                + (kept == 0 ? "" : " " + kept + " left as " + (kept == 1 ? "it is" : "they are")
                        + ", as you've changed " + (kept == 1 ? "it" : "them") + " since.");
        return new Done(text, back, List.of());
    }

    /**
     * Refuses the whole proposal if this tune has changed since it was proposed (on another device,
     * say), before anything is done: a proposal is applied whole or not at all (builder note 50).
     * One deleted since is passed over, as before; a proposal from before versions isn't checked.
     */
    private void unchangedSince(long tuneId, Long version) {
        if (version != null) {
            stored.findOneById(tuneId).ifPresent(now -> io.github.connor2110.pipepractice.api.Versions.check(version, now.getVersion()));
        }
    }

    /** Adds or changes the plan, through PlanService as the Plans screen does, checked again now. */
    private Done applyPlan(ProposalEntity proposal) {
        PlanProposal preview = json.readValue(proposal.getPayload(), PlanProposal.class);
        if (preview.planId() == null) {
            SessionPlanResponse added = plans.add(preview.plan());
            proposal.applied(json.writeValueAsString(new PlanMade(added, null)));
            return new Done("Saved " + added.name() + ".", 1, List.of());
        }
        // As it is now, for Undo; and refused if it's changed since Claude proposed this (builder note 50).
        SessionPlanResponse before = plans.get(preview.planId());
        SessionPlanResponse changed = plans.change(preview.planId(), preview.plan(),
                preview.before() == null ? null : preview.before().version());
        proposal.applied(json.writeValueAsString(new PlanMade(changed, before)));
        return new Done("Changed " + changed.name() + ".", 1, List.of());
    }

    /**
     * Takes back what applying the proposal did: the tunes it added (one the piper has since used or
     * changed stays, as it's theirs now, and is counted), the plan it added, or the plan as it was
     * before the change (unless the piper has changed it since).
     */
    @Transactional
    public Done undo(UUID id) {
        ProposalEntity proposal = find(id);
        if (!proposal.isApplied() || proposal.isUndone()) {
            throw new ConflictException("There's nothing to undo");
        }
        if (PiperChanges.handles(proposal.getKind())) {
            return more.undo(proposal);
        }
        if (SetFormatChanges.handles(proposal.getKind())) {
            return setsAndFormats.undo(proposal);
        }
        if (LogChanges.handles(proposal.getKind())) {
            return logChanges.undo(proposal);
        }
        if (TonightChanges.handles(proposal.getKind())) {
            return tonight.undo(proposal);
        }
        if (DateChanges.handles(proposal.getKind())) {
            return dates.undo(proposal);
        }
        if (proposal.getKind().equals(SET_ROTATION)) {
            return undoRotation(proposal);
        }
        if (proposal.getKind().equals(CHANGE_TUNES)) {
            return undoTuneChanges(proposal);
        }
        if (!proposal.getKind().equals(ADD_TUNES)) {
            return undoPlan(proposal);
        }
        List<Made> added = json.readValue(proposal.getMade(), new TypeReference<List<Made>>() { });
        int removed = 0;
        int kept = 0;
        // Checked first, not caught: an exception out of TuneService.delete would mark this whole
        // transaction for rollback, and the undo would fail.
        for (Made made : added) {
            Optional<TuneEntity> tune = stored.findOneById(made.id());
            if (tune.isEmpty()) {
                continue; // Deleted by the piper since: nothing to take back.
            }
            // Archived since is the piper's doing too: it stays archived, to restore.
            if (tune.get().isArchived() || theirsSince(tune.get(), made)) {
                kept++;
                continue;
            }
            tunes.delete(made.id());
            removed++;
        }
        proposal.undone();
        String text = "Took " + count(removed) + " back out."
                + (kept == 0 ? "" : " " + kept + " stay" + (kept == 1 ? "s" : "") + ", as you've used or changed them since.");
        return new Done(text, removed, List.of());
    }

    /**
     * Whether the piper has made a tune their own since it was added: practised it, put it in a
     * set, or changed it (its name, type, focus, key or rotation). Undo leaves such a tune alone.
     */
    private boolean theirsSince(TuneEntity tune, Made made) {
        return sessions.hasPlayedTune(made.id())
                || !fixedSets.containingTune(made.id()).isEmpty()
                || !tune.getName().equals(made.name())
                || tune.getType() != made.type()
                || tune.isFocus()
                || tune.getKey() != null
                || !tune.isInRotation();
    }

    /**
     * Takes back a plan proposal: the plan it added is deleted, or the plan it changed is put back as
     * it was. Only if the plan is still as applying left it: one the piper has changed since is
     * theirs, and is left alone.
     */
    private Done undoPlan(ProposalEntity proposal) {
        PlanMade made = json.readValue(proposal.getMade(), PlanMade.class);
        SessionPlanResponse saved = made.saved();
        SessionPlanResponse before = made.before();
        SessionPlanRequest putBack = before == null ? null : new SessionPlanRequest(before.name(), before.blocks());
        // Checked first, not caught: an exception out of PlanService would mark this whole
        // transaction for rollback, and the undo would fail.
        Optional<SessionPlanResponse> now = plans.list().stream().filter(plan -> plan.id() == saved.id()).findFirst();
        String text;
        if (now.isEmpty()) {
            text = "That plan has been archived since, so there's nothing to take back.";
        } else if (!now.get().name().equals(saved.name()) || !now.get().blocks().equals(saved.blocks())) {
            text = "You've changed " + now.get().name() + " since, so I've left it as it is.";
        } else if (putBack == null) {
            plans.delete(saved.id());
            text = "Took " + saved.name() + " back out.";
        } else if (plans.problem(putBack).isPresent()) {
            text = "I can't put " + before.name() + " back as it was: a set or format it used has been archived "
                    + "since. It's left as it is.";
        } else {
            plans.change(saved.id(), putBack);
            text = "Put " + before.name() + " back as it was.";
        }
        proposal.undone();
        return new Done(text, 1, List.of());
    }

    /** Locked until this transaction ends: applying and undoing happen once each, whoever asks twice. */
    private ProposalEntity find(UUID id) {
        // Proposals are kept 90 days (OldProposals): an older one is gone, and saying so is all
        // there is to do.
        return proposals.findLocked(id).orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND, "That proposal isn't here any more: Birl keeps the assistant's "
                        + "proposals for " + OldProposals.DAYS + " days."));
    }

    /**
     * The name to add: the catalogue's spelling, which corrects a misspelling or a shortened name,
     * unless only a leading "The" differs (ignoring capitals), when the piper's own stands (Connor,
     * 10 Dec 2026: "Yes, keep theirs"; builder note 44).
     */
    static String spelling(String piper, String catalogue) {
        String theirs = piper.strip();
        boolean oneHasThe = hasThe(theirs) != hasThe(catalogue);
        return oneHasThe && withoutThe(theirs).equalsIgnoreCase(withoutThe(catalogue)) ? theirs : catalogue;
    }

    private static boolean hasThe(String name) {
        return name.strip().regionMatches(true, 0, "the ", 0, 4);
    }

    private static String withoutThe(String name) {
        String stripped = name.strip();
        return hasThe(stripped) ? stripped.substring(4).strip() : stripped;
    }

    /** Up to eight names, then how many more. */
    static String names(List<String> names) {
        return names.size() <= 8 ? String.join(", ", names)
                : String.join(", ", names.subList(0, 8)) + " and " + (names.size() - 8) + " more";
    }

    /** A proposal the app showed, by id, and whether the piper said no to it ("Don't", "Cancel"). */
    public record Shown(UUID id, boolean declined) {
    }

    /**
     * Birl's own line for the assistant about proposals it showed in an earlier reply: what each
     * was and what the piper did with it (builder notes 40 and 41). Empty if none is found.
     */
    @Transactional(readOnly = true)
    public Optional<String> record(List<Shown> shown) {
        List<String> lines = new ArrayList<>();
        for (Shown one : shown) {
            proposals.findOneById(one.id()).ifPresent(proposal -> {
                String what = proposal.getSummary() != null ? proposal.getSummary() : proposal.getKind().toLowerCase(java.util.Locale.UK);
                String outcome = proposal.isUndone() ? "the piper confirmed it, then undid it"
                        : proposal.isApplied() ? "the piper confirmed it"
                        : one.declined() ? "the piper said no to it"
                        : "the piper hasn't answered it yet; its card is still there";
                lines.add("you proposed " + what + "; " + outcome);
            });
        }
        return lines.isEmpty() ? Optional.empty() : Optional.of("[Birl: " + String.join(". Also, ", lines) + ".]");
    }

    private static String count(int tunes) {
        return tunes == 1 ? "1 tune" : tunes + " tunes";
    }

    /**
     * A name as the duplicate checks compare it: spaces and capitals aside, and a leading "The"
     * aside too (PLAN.md section 9: with or without it, the same tune). Since a piper's own "The"
     * now stands (builder note 44), "The Curlew" and "Curlew" must still count as one.
     */
    private static String key(String name) {
        return withoutThe(name.strip()).replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
