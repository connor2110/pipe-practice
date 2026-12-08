package io.github.connor2110.pipepractice.api.assistant;

import io.github.connor2110.pipepractice.api.ConflictException;
import io.github.connor2110.pipepractice.api.assistant.PiperChanges.Change;
import io.github.connor2110.pipepractice.api.assistant.PiperChanges.Line;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetEntity;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetRepository;
import io.github.connor2110.pipepractice.api.session.SessionLog;
import io.github.connor2110.pipepractice.api.session.SessionLog.PlayedItemBody;
import io.github.connor2110.pipepractice.api.session.SessionLog.SessionBody;
import io.github.connor2110.pipepractice.api.session.SessionLog.SessionRequest;
import io.github.connor2110.pipepractice.api.tune.TuneEntity;
import io.github.connor2110.pipepractice.api.tune.TuneRepository;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * The practice log through the assistant (builder note 33; Connor, 8 Dec 2026, chose the narrow
 * way): a night logged from what the piper says, or one night they name corrected. Only that night
 * is read, and only when asked (docs/PRIVACY.md, "The assistant"). Each is a proposal the piper
 * confirms, with Undo, written through SessionLog as the app writes it.
 */
@Service
public class LogChanges {

    static final String LOG = "LOG";

    static boolean handles(String kind) {
        return kind.equals(LOG);
    }

    /** A night to log ({@code sessionId} null) or one to correct, with its items as they were. */
    public record LogEdit(Long sessionId, LocalDate date, List<PlayedItemBody> items, List<PlayedItemBody> before) {
    }

    /** The session the yes logged or corrected, and its items after. */
    record LogMade(long sessionId, List<PlayedItemBody> after) {
    }

    /** One night as the assistant reads it: each item's set (if any) and tunes, by id and name. */
    public record Night(long sessionId, LocalDate date, List<NightItem> items) {
    }

    public record NightItem(Long fixedSetId, String fixedSet, List<NightTune> tunes) {
    }

    public record NightTune(long tuneId, String name, boolean played) {
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.UK);

    private final PiperChanges shared;
    private final SessionLog log;
    private final TuneRepository tunes;
    private final FixedSetRepository sets;
    private final ObjectMapper json;

    LogChanges(PiperChanges shared, SessionLog log, TuneRepository tunes, FixedSetRepository sets, ObjectMapper json) {
        this.shared = shared;
        this.log = log;
        this.tunes = tunes;
        this.sets = sets;
        this.json = json;
    }

    /** The sessions logged on that one date: only it, for the piper who asked about it. */
    public List<Night> night(LocalDate date) {
        return log.list(date, date).stream().map(session -> new Night(session.id(), session.date(),
                session.items().stream().map(item -> new NightItem(item.fixedSetId(),
                        item.fixedSetId() == null ? null : sets.findOneById(item.fixedSetId()).map(FixedSetEntity::getName)
                                .orElse("a set"),
                        item.tunes().stream().map(tune -> new NightTune(tune.tuneId(), name(tune.tuneId()), tune.played()))
                                .toList()))
                        .toList()))
                .toList();
    }

    /** Proposes logging a night, or correcting one; tried first, as the app's own save would be. */
    public Proposals.Proposal propose(Long sessionId, LocalDate date, List<PlayedItemBody> items, LocalDate today) {
        if (items.isEmpty() || items.size() > 50) {
            throw new IllegalArgumentException("Give between 1 and 50 items, each with its tunes");
        }
        if (items.stream().anyMatch(item -> item.tunes() == null || item.tunes().isEmpty() || item.tunes().size() > 30)) {
            throw new IllegalArgumentException("Each item needs 1 to 30 tunes");
        }
        List<PlayedItemBody> before = null;
        LocalDate day = date;
        if (sessionId != null) {
            SessionBody now = log.get(sessionId);
            before = now.items();
            day = now.date();
            if (before.equals(items)) {
                throw new IllegalArgumentException("That night is logged like that already");
            }
        } else if (date == null || date.isAfter(today)) {
            throw new IllegalArgumentException("Give the night's date: today or before");
        }
        LogEdit edit = new LogEdit(sessionId, day, List.copyOf(items), before);
        shared.tryOut(() -> save(edit)).ifPresent(refused -> {
            throw new IllegalArgumentException(refused);
        });
        List<Line> lines = new ArrayList<>();
        int count = Math.max(items.size(), before == null ? 0 : before.size());
        for (int i = 0; i < count; i++) {
            PlayedItemBody was = before == null || i >= before.size() ? null : before.get(i);
            PlayedItemBody is = i >= items.size() ? null : items.get(i);
            if (was != null && was.equals(is)) {
                continue;
            }
            lines.add(new Line(describe(is != null ? is : was), was == null ? "" : played(was),
                    is == null ? "Taken out" : played(is)));
        }
        String when = DAY.format(day);
        return shared.save(LOG, edit, sessionId == null
                ? new Change("To log, " + when, "Log it", lines)
                : new Change("To change, " + when, "Change it", lines));
    }

    private SessionBody save(LogEdit edit) {
        if (edit.sessionId() == null) {
            return log.start(new SessionRequest(edit.date(), null, null, edit.items()), null).session();
        }
        if (!log.get(edit.sessionId()).items().equals(edit.before())) {
            throw new ConflictException("That night has changed since: ask again for the change you want");
        }
        return log.replaceItems(edit.sessionId(), edit.items());
    }

    private String describe(PlayedItemBody item) {
        String names = item.tunes().stream().map(tune -> name(tune.tuneId())).collect(Collectors.joining(", "));
        return item.fixedSetId() == null ? names
                : sets.findOneById(item.fixedSetId()).map(FixedSetEntity::getName).orElse("A set") + ": " + names;
    }

    private static String played(PlayedItemBody item) {
        long played = item.tunes().stream().filter(SessionLog.PlayedTuneBody::played).count();
        return played == item.tunes().size() ? "Played" : played == 0 ? "Not played"
                : played + " of " + item.tunes().size() + " played";
    }

    private String name(long tuneId) {
        return tunes.findAllById(List.of(tuneId)).stream().map(TuneEntity::getName).findFirst().orElse("A tune");
    }

    Proposals.Done apply(ProposalEntity proposal) {
        LogEdit edit = json.readValue(proposal.getPayload(), LogEdit.class);
        SessionBody saved = save(edit);
        proposal.applied(json.writeValueAsString(new LogMade(saved.id(), saved.items())));
        return new Proposals.Done(edit.sessionId() == null ? "Logged " + DAY.format(edit.date()) + "."
                : "Changed " + DAY.format(edit.date()) + ".", 1, List.of());
    }

    /** Takes it back while the night is as the yes left it: a night logged is taken out, a correction put back. */
    Proposals.Done undo(ProposalEntity proposal) {
        LogEdit edit = json.readValue(proposal.getPayload(), LogEdit.class);
        LogMade made = json.readValue(proposal.getMade(), LogMade.class);
        Optional<SessionBody> now = log.list(edit.date(), edit.date()).stream()
                .filter(session -> session.id() == made.sessionId()).findFirst();
        Proposals.Done done;
        if (now.isEmpty() || !now.get().items().equals(made.after())) {
            done = new Proposals.Done("You've changed that night since, so I've left it as it is.", 0, List.of());
        } else if (edit.sessionId() == null) {
            log.delete(made.sessionId());
            done = new Proposals.Done("Took " + DAY.format(edit.date()) + " back out of your log.", 1, List.of());
        } else {
            log.replaceItems(made.sessionId(), edit.before());
            done = new Proposals.Done("Put " + DAY.format(edit.date()) + " back as it was.", 1, List.of());
        }
        proposal.undone();
        return done;
    }

    /** For tools: the items as Claude gave them. */
    static List<PlayedItemBody> items(Object given) {
        List<?> list = given instanceof List<?> items ? items : List.of();
        return list.stream().filter(Map.class::isInstance).map(Map.class::cast)
                .map(item -> new PlayedItemBody(item.get("fixedSetId") instanceof Number set ? set.longValue() : null,
                        (item.get("tunes") instanceof List<?> tunes ? tunes : List.of()).stream()
                                .filter(Map.class::isInstance).map(Map.class::cast)
                                .map(tune -> new SessionLog.PlayedTuneBody(tune.get("tuneId") instanceof Number id
                                        ? id.longValue() : -1L, !Boolean.FALSE.equals(tune.get("played"))))
                                .toList()))
                .toList();
    }
}
