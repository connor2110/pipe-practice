package io.github.connor2110.pipepractice.api.assistant;

import io.github.connor2110.pipepractice.api.ConflictException;
import io.github.connor2110.pipepractice.api.archive.Archive;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetRepository;
import io.github.connor2110.pipepractice.api.format.FormatRepository;
import io.github.connor2110.pipepractice.api.plan.PlanService;
import io.github.connor2110.pipepractice.api.plan.SessionPlanRepository;
import io.github.connor2110.pipepractice.api.settings.SettingsService;
import io.github.connor2110.pipepractice.api.settings.SettingsService.SettingsBody;
import io.github.connor2110.pipepractice.api.tune.TuneRepository;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

/**
 * More of what a piper can do, for the assistant (builder note 33, Connor, 8 Dec 2026: "basically
 * every action a user would want to do"): archiving and restoring, the plans' rotation order, and
 * settings. Each is a proposal the piper confirms, with Undo, made through the same services as the
 * screens. The app shows each with one preview: a title, each thing changing (as it is, and as it
 * would be), and the action.
 */
@Service
public class PiperChanges {

    static final String ARCHIVE = "ARCHIVE";
    static final String PLAN_ORDER = "PLAN_ORDER";
    static final String SETTINGS = "SETTINGS";

    static boolean handles(String kind) {
        return kind.equals(ARCHIVE) || kind.equals(PLAN_ORDER) || kind.equals(SETTINGS);
    }

    /**
     * What the piper is shown: a title ("To Archive"), the button ("Archive 3 Things"), and each thing
     * changing, as it is ({@code before}) and as it would be ({@code after}); either may be empty.
     */
    public record Change(String title, String action, List<Line> lines) {
    }

    public record Line(String name, String before, String after) {
    }

    /** Joining words that stay lower case in a title unless first or last (builder note 62). */
    private static final java.util.Set<String> SMALL_WORDS = java.util.Set.of("a", "an", "the", "and", "or", "of", "to",
            "in", "on", "for", "by", "at", "with");

    /**
     * Title case, as the web app's {@code titleCase} (builder note 62; DESIGN.md, "Capitals"): a
     * capital on every word but the small joining words unless first or last. A word that already
     * has a capital ("MSR") or starts with a figure ("2/4") is left as it is: "usual length of a 2/4
     * march" → "Usual Length of a 2/4 March". For the app's own words only, never a piper's.
     */
    static String titleCase(String words) {
        String[] parts = words.split(" ", -1);
        for (int i = 0; i < parts.length; i++) {
            String word = parts[i];
            String lower = word.toLowerCase(Locale.UK);
            if (i != 0 && i != parts.length - 1 && SMALL_WORDS.contains(lower)) {
                parts[i] = lower;
            } else if (!word.isEmpty() && !Character.isDigit(word.charAt(0)) && word.equals(lower)) {
                int first = 0;
                while (first < word.length() && !Character.isLetter(word.charAt(first))) {
                    first++;
                }
                if (first < word.length()) {
                    parts[i] = word.substring(0, first) + Character.toUpperCase(word.charAt(first)) + word.substring(first + 1);
                }
            }
        }
        return String.join(" ", parts);
    }

    /** Something to archive or restore, by kind and id, with its name. */
    record Item(Archive.Kind kind, long id, String name) {
    }

    /** Archiving ({@code archive} true) or restoring these. */
    record ArchiveProposal(boolean archive, List<Item> items) {
    }

    /** The plans in use, in the order they were and the order they would be. */
    record OrderProposal(List<Long> before, List<Long> after) {
    }

    record SettingsProposal(SettingsBody before, SettingsBody after) {
    }

    /** A change to the settings, each part left out (null) to keep it as it is. */
    public record SettingsAsked(Integer usualMinutes, Integer restSeconds, LocalDate targetDate, String targetName,
            boolean clearTarget, Boolean advanced, Boolean tuneKeys, Map<TuneType, Integer> usualLengths) {
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK);

    private final ProposalRepository proposals;
    private final Archive archive;
    private final TuneRepository tunes;
    private final FixedSetRepository sets;
    private final FormatRepository formats;
    private final SessionPlanRepository planRows;
    private final PlanService plans;
    private final SettingsService settings;
    private final TransactionTemplate dryRun;
    private final ObjectMapper json;

    PiperChanges(ProposalRepository proposals, Archive archive, TuneRepository tunes, FixedSetRepository sets,
            FormatRepository formats, SessionPlanRepository planRows, PlanService plans, SettingsService settings,
            PlatformTransactionManager transactions, ObjectMapper json) {
        this.proposals = proposals;
        this.archive = archive;
        this.tunes = tunes;
        this.sets = sets;
        this.formats = formats;
        this.planRows = planRows;
        this.plans = plans;
        this.settings = settings;
        this.dryRun = new TransactionTemplate(transactions);
        this.dryRun.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.json = json;
    }

    // Archiving and restoring.

    /**
     * Proposes archiving or restoring these, each the piper's own. Tried first in a transaction
     * that's always rolled back, so Archive's own rules (the last tune in a set, what a plan uses)
     * are checked together, as the yes would make them, and a refusal goes back to Claude.
     */
    public Proposals.Proposal proposeArchive(boolean archiving, List<Map.Entry<Archive.Kind, Long>> asked) {
        if (asked.isEmpty() || asked.size() > Proposals.MAX_TUNES) {
            throw new IllegalArgumentException("Give between 1 and " + Proposals.MAX_TUNES + " things to "
                    + (archiving ? "archive" : "restore"));
        }
        List<Item> items = new ArrayList<>();
        for (Map.Entry<Archive.Kind, Long> one : asked) {
            Item item = new Item(one.getKey(), one.getValue(), nameOf(one.getKey(), one.getValue()));
            if (items.stream().noneMatch(seen -> seen.kind() == item.kind() && seen.id() == item.id())) {
                items.add(item);
            }
        }
        List<Item> changing = items.stream().filter(item -> isArchived(item) != archiving).toList();
        if (changing.isEmpty()) {
            throw new IllegalArgumentException("Those are all " + (archiving ? "archived" : "in use") + " already");
        }
        ArchiveProposal proposal = new ArchiveProposal(archiving, inOrder(changing, archiving));
        Optional<String> refused = tryOut(() -> run(proposal));
        if (refused.isPresent()) {
            throw new IllegalArgumentException(refused.get());
        }
        return save(ARCHIVE, proposal, preview(proposal));
    }

    /**
     * Archive first what holds others (a plan before its set, a set before its last tune); restore
     * the other way round.
     */
    private static List<Item> inOrder(List<Item> items, boolean archiving) {
        Comparator<Item> order = Comparator.comparingInt(item -> List.of(Archive.Kind.PLAN, Archive.Kind.FIXED_SET,
                Archive.Kind.FORMAT, Archive.Kind.TUNE).indexOf(item.kind()));
        return items.stream().sorted(archiving ? order : order.reversed()).toList();
    }

    private void run(ArchiveProposal proposal) {
        for (Item item : proposal.items()) {
            if (proposal.archive()) {
                archive.archive(item.kind(), item.id());
            } else {
                archive.restore(item.kind(), item.id());
            }
        }
    }

    private static Change preview(ArchiveProposal proposal) {
        int count = proposal.items().size();
        String things = count + " " + (count == 1 ? "Thing" : "Things");
        return new Change(proposal.archive() ? "To Archive" : "To Restore",
                (proposal.archive() ? "Archive " : "Restore ") + things,
                proposal.items().stream().map(item -> new Line(item.name(), kindName(item.kind()), "")).toList());
    }

    private static String kindName(Archive.Kind kind) {
        return switch (kind) {
            case TUNE -> "Tune";
            case FIXED_SET -> "Fixed Set";
            case FORMAT -> "Format";
            case PLAN -> "Plan";
        };
    }

    private String nameOf(Archive.Kind kind, long id) {
        Optional<String> name = switch (kind) {
            case TUNE -> tunes.findOneById(id).map(tune -> tune.getName());
            case FIXED_SET -> sets.findOneById(id).map(set -> set.getName());
            case FORMAT -> formats.findOneById(id).map(format -> format.getName());
            case PLAN -> planRows.findOneById(id).map(plan -> plan.getName());
        };
        return name.orElseThrow(() -> new IllegalArgumentException("No " + kindName(kind).toLowerCase(Locale.UK)
                + " with id " + id));
    }

    private boolean isArchived(Item item) {
        return switch (item.kind()) {
            case TUNE -> tunes.findOneById(item.id()).orElseThrow().isArchived();
            case FIXED_SET -> sets.findOneById(item.id()).orElseThrow().isArchived();
            case FORMAT -> formats.findOneById(item.id()).orElseThrow().isArchived();
            case PLAN -> planRows.findOneById(item.id()).orElseThrow().isArchived();
        };
    }

    // The plans' rotation order.

    /** Proposes the plans in use in this order: every one of them, once. */
    public Proposals.Proposal proposePlanOrder(List<Long> order) {
        List<PlanService.SessionPlanResponse> now = plans.list();
        List<Long> before = now.stream().map(PlanService.SessionPlanResponse::id).toList();
        if (order.size() != before.size() || !new java.util.HashSet<>(order).equals(new java.util.HashSet<>(before))) {
            throw new IllegalArgumentException("Give every plan's id once, in the new order (list_plans): " + before);
        }
        if (order.equals(before)) {
            throw new IllegalArgumentException("The plans are in that order already");
        }
        OrderProposal proposal = new OrderProposal(before, List.copyOf(order));
        List<Line> lines = new ArrayList<>();
        for (int i = 0; i < order.size(); i++) {
            long id = order.get(i);
            String name = now.stream().filter(plan -> plan.id() == id).findFirst().orElseThrow().name();
            lines.add(new Line(name, ordinal(before.indexOf(id) + 1), ordinal(i + 1)));
        }
        return save(PLAN_ORDER, proposal, new Change("New Rotation Order", "Reorder the Plans", lines));
    }

    private static String ordinal(int position) {
        String suffix = position % 100 >= 11 && position % 100 <= 13 ? "th"
                : switch (position % 10) {
                    case 1 -> "st";
                    case 2 -> "nd";
                    case 3 -> "rd";
                    default -> "th";
                };
        return position + suffix;
    }

    private List<Long> currentOrder() {
        return plans.list().stream().map(PlanService.SessionPlanResponse::id).toList();
    }

    // Settings.

    /** Proposes the settings with these changed, checked as the Settings screen's save would check them. */
    public Proposals.Proposal proposeSettings(SettingsAsked asked) {
        SettingsBody before = settings.get();
        LocalDate date = asked.clearTarget() ? null : either(asked.targetDate(), before.targetDate());
        String name = asked.clearTarget() ? null : either(asked.targetName(), before.targetName());
        if ((date == null) != (name == null || name.isBlank())) {
            throw new IllegalArgumentException("A date to be ready for needs both a name and a date");
        }
        Map<TuneType, Integer> lengths = new EnumMap<>(TuneType.class);
        lengths.putAll(before.usualLengths());
        if (asked.usualLengths() != null) {
            asked.usualLengths().forEach((type, seconds) -> {
                if (type == TuneType.PIOBAIREACHD) {
                    throw new IllegalArgumentException("A piobaireachd's usual length is short, medium or long: "
                            + "the assistant can't change those yet");
                }
                if (seconds == null || seconds < 10 || seconds > 3600) {
                    throw new IllegalArgumentException("A usual length is 10 seconds to an hour");
                }
                lengths.put(type, seconds);
            });
        }
        int minutes = either(asked.usualMinutes(), before.usualMinutes());
        int rest = either(asked.restSeconds(), before.restSeconds());
        if (minutes < 1 || minutes > 600) {
            throw new IllegalArgumentException("A usual session is 1 to 600 minutes");
        }
        if (rest < 0 || rest > 600 || rest % 30 != 0) {
            throw new IllegalArgumentException("The rest is 0 to 10 minutes, in half minutes");
        }
        boolean advanced = Boolean.TRUE.equals(either(asked.advanced(), before.advanced()));
        boolean keys = Boolean.TRUE.equals(either(asked.tuneKeys(), before.tuneKeys()));
        SettingsBody after = new SettingsBody(minutes, date, name == null ? null : name.strip(), lengths,
                before.piobaireachdLengths(), advanced, keys && advanced, rest, null, null);
        List<Line> lines = settingsLines(before, after);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("The settings are like that already");
        }
        return save(SETTINGS, new SettingsProposal(before, after), new Change("Settings to Change",
                "Change " + (lines.size() == 1 ? "1 Setting" : lines.size() + " Settings"), lines));
    }

    /** What was asked, or else what it is now (which may be nothing). */
    private static <T> T either(T asked, T now) {
        return asked != null ? asked : now;
    }

    private static List<Line> settingsLines(SettingsBody before, SettingsBody after) {
        List<Line> lines = new ArrayList<>();
        if (before.usualMinutes() != after.usualMinutes()) {
            lines.add(new Line("Usual Session", before.usualMinutes() + " minutes", after.usualMinutes() + " minutes"));
        }
        if (!Objects.equals(before.restSeconds(), after.restSeconds())) {
            lines.add(new Line("Rest Between Items", rest(before.restSeconds()), rest(after.restSeconds())));
        }
        if (!Objects.equals(before.targetDate(), after.targetDate()) || !Objects.equals(before.targetName(), after.targetName())) {
            lines.add(new Line("A Date to Be Ready For", target(before), target(after)));
        }
        if (!Objects.equals(before.advanced(), after.advanced())) {
            lines.add(new Line("Advanced", onOff(before.advanced()), onOff(after.advanced())));
        }
        if (!Objects.equals(before.tuneKeys(), after.tuneKeys())) {
            lines.add(new Line("Tune Keys", onOff(before.tuneKeys()), onOff(after.tuneKeys())));
        }
        for (TuneType type : TuneType.values()) {
            Integer was = before.usualLengths().get(type);
            Integer is = after.usualLengths().get(type);
            if (!Objects.equals(was, is)) {
                lines.add(new Line(titleCase("Usual length of a " + type.displayName()), seconds(was), seconds(is)));
            }
        }
        return lines;
    }

    private static String rest(Integer seconds) {
        if (seconds == null || seconds == 0) {
            return "None";
        }
        return seconds % 60 == 0 ? seconds / 60 + (seconds == 60 ? " minute" : " minutes")
                : seconds < 60 ? "30 seconds" : seconds / 60 + "½ minutes";
    }

    private static String target(SettingsBody body) {
        return body.targetDate() == null ? "None" : body.targetName() + ", " + DAY.format(body.targetDate());
    }

    private static String onOff(Boolean on) {
        return Boolean.TRUE.equals(on) ? "On" : "Off";
    }

    private static String seconds(Integer seconds) {
        return seconds == null ? "" : seconds / 60 + ":" + String.format("%02d", seconds % 60);
    }

    // Applying and undoing, all or nothing: a refusal leaves everything as it was.

    Proposals.Done apply(ProposalEntity proposal) {
        Proposals.Done done = switch (proposal.getKind()) {
            case ARCHIVE -> {
                ArchiveProposal archiving = json.readValue(proposal.getPayload(), ArchiveProposal.class);
                run(archiving);
                int count = archiving.items().size();
                yield new Proposals.Done((archiving.archive() ? "Archived " : "Restored ") + count
                        + (count == 1 ? " thing." : " things."), count, List.of());
            }
            case PLAN_ORDER -> {
                OrderProposal order = json.readValue(proposal.getPayload(), OrderProposal.class);
                if (!currentOrder().equals(order.before())) {
                    throw new ConflictException("Your plans have changed since: ask again for the order you want");
                }
                plans.reorder(new PlanService.OrderRequest(order.after()));
                yield new Proposals.Done("Reordered the plans.", 1, List.of());
            }
            default -> {
                SettingsProposal change = json.readValue(proposal.getPayload(), SettingsProposal.class);
                boolean dates = changesTheDate(change);
                if (!asCompared(settings.get(), dates).equals(asCompared(change.before(), dates))) {
                    // Changed since it was proposed (on another device, say): nothing done (builder note 50).
                    throw new ConflictException(io.github.connor2110.pipepractice.api.Versions.CHANGED);
                }
                settings.replace(dates ? change.after() : withoutDates(change.after()));
                yield new Proposals.Done("Changed your settings.", 1, List.of());
            }
        };
        proposal.applied("{}");
        return done;
    }

    Proposals.Done undo(ProposalEntity proposal) {
        Proposals.Done done = switch (proposal.getKind()) {
            case ARCHIVE -> {
                ArchiveProposal archiving = json.readValue(proposal.getPayload(), ArchiveProposal.class);
                // Only what's still as the yes left it; the rest the piper has changed since.
                List<Item> back = archiving.items().stream().filter(item -> isArchived(item) == archiving.archive()).toList();
                run(new ArchiveProposal(!archiving.archive(), inOrder(back, !archiving.archive())));
                int kept = archiving.items().size() - back.size();
                yield new Proposals.Done((archiving.archive() ? "Restored " : "Archived ") + back.size()
                        + (back.size() == 1 ? " thing again." : " things again.")
                        + (kept == 0 ? "" : " " + kept + " left as you've changed " + (kept == 1 ? "it" : "them") + " since."),
                        back.size(), List.of());
            }
            case PLAN_ORDER -> {
                OrderProposal order = json.readValue(proposal.getPayload(), OrderProposal.class);
                if (!currentOrder().equals(order.after())) {
                    yield new Proposals.Done("You've changed the plans since, so I've left their order as it is.", 0, List.of());
                }
                plans.reorder(new PlanService.OrderRequest(order.before()));
                yield new Proposals.Done("Put the plans back in their old order.", 1, List.of());
            }
            default -> {
                SettingsProposal change = json.readValue(proposal.getPayload(), SettingsProposal.class);
                boolean dates = changesTheDate(change);
                // The settings as the yes left them, whatever their version (a save is a new one).
                if (!asCompared(settings.get(), dates).equals(asCompared(change.after(), dates))) {
                    yield new Proposals.Done("You've changed your settings since, so I've left them as they are.", 0,
                            List.of());
                }
                settings.replace(dates ? change.before() : withoutDates(change.before()));
                yield new Proposals.Done("Put your settings back as they were.", 1, List.of());
            }
        };
        proposal.undone();
        return done;
    }

    Proposals.Proposal save(String kind, Object payload, Change preview) {
        ProposalEntity saved = proposals.save(new ProposalEntity(kind, json.writeValueAsString(payload),
                preview.title() + ": " + Proposals.names(preview.lines().stream()
                        .map(line -> line.name() + (line.after().isEmpty() ? "" : " (" + (line.before().isEmpty() ? ""
                                : line.before() + " to ") + line.after() + ")"))
                        .toList())));
        return new Proposals.Proposal(saved.getId(), kind, null, null, null, null, preview);
    }

    /** Runs it in its own transaction, always rolled back: the refusal it meets, if any. */
    Optional<String> tryOut(Runnable change) {
        try {
            dryRun.executeWithoutResult(status -> {
                status.setRollbackOnly();
                change.run();
            });
            return Optional.empty();
        } catch (ResponseStatusException refused) {
            return Optional.of(Objects.requireNonNullElse(refused.getReason(), "Birl refused that"));
        }
    }

    /**
     * Whether a settings card changed the date to be ready for: only one proposed before the dates
     * had tools of their own (builder note 54) can. Any other leaves the dates alone, as they now
     * change one at a time, so the date in charge moving since (another date added, or this one
     * passed) neither refuses it nor is undone by it (drone's review of #171).
     */
    private static boolean changesTheDate(SettingsProposal change) {
        return !Objects.equals(change.before().targetDate(), change.after().targetDate())
                || !Objects.equals(change.before().targetName(), change.after().targetName());
    }

    /** The settings as a card compares them: without their version, and without the date unless it changes it. */
    private static SettingsBody asCompared(SettingsBody body, boolean dates) {
        return dates ? unversioned(body) : unversioned(withoutDates(body));
    }

    /** The settings, saved without touching the dates (SettingsService: datesSeparately). */
    private static SettingsBody withoutDates(SettingsBody body) {
        return new SettingsBody(body.usualMinutes(), null, null, body.usualLengths(), body.piobaireachdLengths(),
                body.advanced(), body.tuneKeys(), body.restSeconds(), body.version(), Boolean.TRUE);
    }

    /** The settings without their version, to compare what they hold. */
    private static SettingsBody unversioned(SettingsBody body) {
        return new SettingsBody(body.usualMinutes(), body.targetDate(), body.targetName(), body.usualLengths(),
                body.piobaireachdLengths(), body.advanced(), body.tuneKeys(), body.restSeconds(), null, null);
    }
}
