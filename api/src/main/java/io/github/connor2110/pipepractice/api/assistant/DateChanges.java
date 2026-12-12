package io.github.connor2110.pipepractice.api.assistant;

import io.github.connor2110.pipepractice.api.ConflictException;
import io.github.connor2110.pipepractice.api.Versions;
import io.github.connor2110.pipepractice.api.assistant.PiperChanges.Change;
import io.github.connor2110.pipepractice.api.assistant.PiperChanges.Line;
import io.github.connor2110.pipepractice.api.settings.DatesService;
import io.github.connor2110.pipepractice.api.settings.DatesService.DateBody;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * The dates to be ready for through the assistant (builder note 54; DESIGN.md, "Several dates to be
 * ready for"): dates to add, from words or a calendar, as one card with a tick per date; and one
 * date changed or removed. Nothing is saved until the piper confirms, and Undo takes it back.
 */
@Service
public class DateChanges {

    static final String ADD_DATES = "ADD_DATES";
    static final String CHANGE_DATE = "CHANGE_DATE";
    /** As many as a piper may have to come (DatesService). */
    static final int MAX_AT_ONCE = 50;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK);

    static boolean handles(String kind) {
        return kind.equals(ADD_DATES) || kind.equals(CHANGE_DATE);
    }

    /**
     * A date as asked for.
     *
     * @param sure false for something the assistant can't tell is an event to be ready for: it goes
     *     in the card unticked, for the piper to tick
     */
    public record Asked(String name, LocalDate day, boolean sure) {
    }

    /** A date on the card: ticked to be added, unless the assistant wasn't sure. */
    public record ProposedDate(String name, LocalDate day, boolean ticked) {
    }

    /**
     * The card: the dates to add, and those left out as the piper has them already (same day, same
     * name bar case and spaces), counted as tunes are.
     */
    public record DatesProposal(List<ProposedDate> dates, List<String> alreadyHave) {
    }

    /**
     * What applying added, for Undo: each date as added (its id, name and day), so Undo leaves one
     * the piper has changed since (drone's review of #177). {@code ids} alone is from the first
     * release of this card, which kept nothing more.
     */
    record Added(List<Long> ids, List<DateBody> dates) {
    }

    /**
     * One date to change, or to remove (no name and day after).
     *
     * @param version the date's when proposed (Versions)
     */
    record DateChange(long id, String nameBefore, LocalDate dayBefore, long version, String name, LocalDate day) {

        boolean removes() {
            return day == null;
        }
    }

    private final DatesService dates;
    private final PiperChanges shared;
    private final ProposalRepository proposals;
    private final ObjectMapper json;

    DateChanges(DatesService dates, PiperChanges shared, ProposalRepository proposals, ObjectMapper json) {
        this.dates = dates;
        this.shared = shared;
        this.proposals = proposals;
        this.json = json;
    }

    /** The piper's dates still to come, soonest first, for the assistant to read. */
    public List<DateBody> toCome(LocalDate today) {
        return dates.list().stream().filter(date -> !date.day().isBefore(today)).toList();
    }

    /**
     * Proposes adding these dates, as one card. A date already past is refused, for the assistant to
     * leave out (its instructions say so); one the piper has is left out and counted; one asked for
     * twice goes in once.
     */
    public Proposals.Proposal proposeDates(List<Asked> asked, LocalDate today) {
        if (asked.isEmpty()) {
            throw new IllegalArgumentException("Give at least one date");
        }
        if (asked.size() > MAX_AT_ONCE) {
            throw new IllegalArgumentException("At most " + MAX_AT_ONCE + " dates at once");
        }
        Set<String> have = new HashSet<>();
        for (DateBody kept : dates.list()) {
            have.add(key(kept.name(), kept.day()));
        }
        Set<String> seen = new HashSet<>();
        List<ProposedDate> toAdd = new ArrayList<>();
        List<String> alreadyHave = new ArrayList<>();
        for (Asked date : asked) {
            String name = date.name() == null ? "" : date.name().strip();
            if (name.isEmpty() || date.day() == null) {
                throw new IllegalArgumentException("Each date needs a name and a day (YYYY-MM-DD)");
            }
            if (name.length() > 100) {
                throw new IllegalArgumentException("A date's name can be at most 100 characters: shorten \"" + name + "\"");
            }
            if (date.day().isBefore(today)) {
                throw new IllegalArgumentException(name + " on " + DAY.format(date.day()) + " has passed: leave out "
                        + "anything already past, and propose the rest");
            }
            if (!seen.add(key(name, date.day()))) {
                continue;
            }
            if (have.contains(key(name, date.day()))) {
                alreadyHave.add(name + ", " + DAY.format(date.day()));
            } else {
                toAdd.add(new ProposedDate(name, date.day(), date.sure()));
            }
        }
        DatesProposal card = new DatesProposal(List.copyOf(toAdd), List.copyOf(alreadyHave));
        ProposalEntity saved = proposals.save(new ProposalEntity(ADD_DATES, json.writeValueAsString(card),
                "adding " + toAdd.size() + (toAdd.size() == 1 ? " date" : " dates") + ": " + Proposals.names(toAdd.stream()
                        .map(date -> date.name() + " (" + DAY.format(date.day()) + (date.ticked() ? "" : ", unticked") + ")")
                        .toList())));
        return new Proposals.Proposal(saved.getId(), ADD_DATES, null, null, null, null, null, null, card);
    }

    /** Proposes changing one date's name or day, or removing it ({@code remove}). */
    public Proposals.Proposal proposeChange(long id, String name, LocalDate day, boolean remove) {
        DateBody date = dates.list().stream().filter(kept -> kept.id() == id).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No date with id " + id + " (list_dates)"));
        if (remove) {
            DateChange change = new DateChange(id, date.name(), date.day(), date.version(), null, null);
            return shared.save(CHANGE_DATE, change, new Change("A date to remove", "Remove it",
                    List.of(new Line(date.name(), DAY.format(date.day()), "Removed"))));
        }
        String newName = name == null || name.isBlank() ? date.name() : name.strip();
        LocalDate newDay = day == null ? date.day() : day;
        if (newName.equals(date.name()) && newDay.equals(date.day())) {
            throw new IllegalArgumentException("That date is like that already");
        }
        // Checked now as DatesService will at the yes, so the piper never confirms a card that fails
        // (drone's review of #177).
        if (newName.length() > 100) {
            throw new IllegalArgumentException("A date's name can be at most 100 characters: shorten \"" + newName + "\"");
        }
        String same = key(newName, newDay);
        if (dates.list().stream().anyMatch(kept -> kept.id() != id && key(kept.name(), kept.day()).equals(same))) {
            throw new IllegalArgumentException("The piper already has " + newName + " on that day (list_dates)");
        }
        DateChange change = new DateChange(id, date.name(), date.day(), date.version(), newName, newDay);
        return shared.save(CHANGE_DATE, change, new Change("A date to change", "Change it",
                List.of(new Line("Date to be ready for", date.name() + ", " + DAY.format(date.day()),
                        newName + ", " + DAY.format(newDay)))));
    }

    /**
     * Saves what the piper confirmed. For a card of dates, the ones ticked ({@code ticked}, their
     * places on the card; null for the card as proposed). A date added meanwhile, or one past the
     * most a piper may have, is passed over and said.
     */
    Proposals.Done apply(ProposalEntity proposal, Set<Integer> ticked) {
        if (proposal.getKind().equals(ADD_DATES)) {
            DatesProposal card = json.readValue(proposal.getPayload(), DatesProposal.class);
            List<DateBody> added = new ArrayList<>();
            List<String> passed = new ArrayList<>();
            // Checked here, not left to DatesService to refuse: a refusal inside the transaction
            // would undo the whole yes.
            LocalDate today = LocalDate.now(AssistantAllowance.UK);
            Set<String> have = new HashSet<>();
            long toCome = 0;
            for (DateBody kept : dates.list()) {
                have.add(key(kept.name(), kept.day()));
                toCome += kept.day().isBefore(today) ? 0 : 1;
            }
            for (int place = 0; place < card.dates().size(); place++) {
                ProposedDate date = card.dates().get(place);
                if (ticked == null ? !date.ticked() : !ticked.contains(place)) {
                    continue;
                }
                if (!have.add(key(date.name(), date.day()))) {
                    passed.add(date.name() + " (you have it already)");
                } else if (!date.day().isBefore(today) && toCome >= MAX_AT_ONCE) {
                    passed.add(date.name() + " (that's " + MAX_AT_ONCE + " dates to come already)");
                } else {
                    added.add(dates.add(new DateBody(null, date.name(), date.day(), null)));
                    toCome += date.day().isBefore(today) ? 0 : 1;
                }
            }
            proposal.applied(json.writeValueAsString(new Added(added.stream().map(DateBody::id).toList(), added)));
            String text = "Added " + added.size() + (added.size() == 1 ? " date." : " dates.")
                    + (passed.isEmpty() ? "" : " Left out: " + String.join("; ", passed) + ".");
            return new Proposals.Done(text, added.size(), List.of());
        }
        DateChange change = json.readValue(proposal.getPayload(), DateChange.class);
        DateBody now = current(change.id()).orElseThrow(() -> new ConflictException(Versions.CHANGED));
        if (now.version() != change.version()) {
            // Changed since it was proposed (on another device, say): nothing done (builder note 50).
            throw new ConflictException(Versions.CHANGED);
        }
        if (change.removes()) {
            dates.remove(change.id(), change.version());
        } else {
            dates.change(change.id(), new DateBody(null, change.name(), change.day(), null), change.version());
        }
        proposal.applied("{}");
        return new Proposals.Done(change.removes() ? "Removed " + change.nameBefore() + "." : "Changed the date.", 1,
                List.of());
    }

    /** Takes back what the yes did, leaving anything the piper has changed since. */
    Proposals.Done undo(ProposalEntity proposal) {
        Proposals.Done done;
        if (proposal.getKind().equals(ADD_DATES)) {
            Added added = json.readValue(proposal.getMade(), Added.class);
            List<DateBody> made = added.dates() != null ? added.dates()
                    : added.ids().stream().map(id -> new DateBody(id, null, null, null)).toList();
            int removed = 0;
            int changed = 0;
            for (DateBody date : made) {
                Optional<DateBody> now = current(date.id());
                if (now.isEmpty()) {
                    continue;
                }
                // One the piper has renamed or moved since is theirs now: left.
                if (date.name() != null && (!now.get().name().equals(date.name()) || !now.get().day().equals(date.day()))) {
                    changed++;
                    continue;
                }
                dates.remove(date.id(), null);
                removed++;
            }
            done = new Proposals.Done("Removed " + removed + (removed == 1 ? " date" : " dates") + " again."
                    + (changed == 0 ? "" : " " + changed + " left as you've changed " + (changed == 1 ? "it" : "them")
                            + " since."), removed, List.of());
        } else {
            done = undoChange(json.readValue(proposal.getPayload(), DateChange.class));
        }
        proposal.undone();
        return done;
    }

    private Proposals.Done undoChange(DateChange change) {
        DateBody before = new DateBody(null, change.nameBefore(), change.dayBefore(), null);
        if (change.removes()) {
            String same = key(change.nameBefore(), change.dayBefore());
            if (dates.list().stream().anyMatch(date -> key(date.name(), date.day()).equals(same))) {
                return new Proposals.Done("You have " + change.nameBefore() + " again already, so I've left it.", 0,
                        List.of());
            }
            dates.add(before);
            return new Proposals.Done("Put " + change.nameBefore() + " back.", 1, List.of());
        }
        Optional<DateBody> now = current(change.id());
        if (now.isEmpty() || !now.get().name().equals(change.name()) || !now.get().day().equals(change.day())) {
            return new Proposals.Done("You've changed that date since, so I've left it as it is.", 0, List.of());
        }
        dates.change(change.id(), before, now.get().version());
        return new Proposals.Done("Put the date back as it was.", 1, List.of());
    }

    private Optional<DateBody> current(long id) {
        return dates.list().stream().filter(date -> Objects.equals(date.id(), id)).findFirst();
    }

    /** "The same date": its day, and its name bar case and spaces (DatesService). */
    private static String key(String name, LocalDate day) {
        return day + " " + name.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
