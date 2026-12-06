package io.github.connor2110.pipepractice.api.session;

import io.github.connor2110.pipepractice.api.NotFoundException;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetRepository;
import io.github.connor2110.pipepractice.api.tune.TuneRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The practice log, written as the piper goes: the app creates a session when it starts, with
 * tonight's items and nothing yet played, then marks each tune played the moment it is ticked
 * ({@code PATCH}). Corrections at the end replace the items ({@code PUT}). Stopping early loses
 * nothing.
 */
@RestController
@RequestMapping("/sessions")
class SessionController {

    record PlayedTuneBody(@NotNull Long tuneId, boolean played) {
    }

    /** @param fixedSetId set when the tunes were a fixed set */
    record PlayedItemBody(Long fixedSetId, @NotEmpty @Size(max = 30) List<@Valid @NotNull PlayedTuneBody> tunes) {
    }

    /**
     * @param sessionPlanId the plan followed; null for an off-plan session
     * @param lengthMinutes the length the piper chose, for the record
     */
    record SessionRequest(@NotNull LocalDate date, @Positive @Max(600) Integer lengthMinutes, Long sessionPlanId,
            @NotNull @Size(max = 50) List<@Valid @NotNull PlayedItemBody> items) {
    }

    record SessionBody(long id, LocalDate date, Integer lengthMinutes, Long sessionPlanId, List<PlayedItemBody> items) {

        static SessionBody of(PracticeSessionEntity session) {
            return new SessionBody(session.getId(), session.getDate(), session.getLengthMinutes(),
                    session.getSessionPlanId(), session.getItems().stream()
                            .map(item -> new PlayedItemBody(item.getFixedSetId(), item.getTunes().stream()
                                    .map(tune -> new PlayedTuneBody(tune.getTuneId(), tune.isPlayed())).toList()))
                            .toList());
        }
    }

    record PlayedBody(boolean played) {
    }

    private final PracticeSessionRepository sessions;
    private final TuneRepository tunes;
    private final FixedSetRepository fixedSets;

    SessionController(PracticeSessionRepository sessions, TuneRepository tunes, FixedSetRepository fixedSets) {
        this.sessions = sessions;
        this.tunes = tunes;
        this.fixedSets = fixedSets;
    }

    /** The longest {@code Idempotency-Key} kept: the app sends a UUID. */
    static final int MAX_KEY_LENGTH = 64;

    /**
     * Starts a session in the log. With an {@code Idempotency-Key}, a repeat of the same start
     * (the app retrying after its connection dropped before the answer came) gets the session
     * already started, {@code 200} rather than {@code 201}, instead of logging a second one.
     */
    @PostMapping
    @Transactional
    ResponseEntity<SessionBody> start(@Valid @RequestBody SessionRequest request,
            @RequestHeader(name = "Idempotency-Key", required = false) String key) {
        if (key != null && (key.isBlank() || key.length() > MAX_KEY_LENGTH)) {
            throw new IllegalArgumentException("An Idempotency-Key is 1 to " + MAX_KEY_LENGTH + " characters");
        }
        if (key != null) {
            var already = sessions.findByStartKey(key);
            if (already.isPresent()) {
                return ResponseEntity.ok(SessionBody.of(already.get()));
            }
        }
        PracticeSessionEntity session = new PracticeSessionEntity(request.date(), request.lengthMinutes(),
                request.sessionPlanId(), key);
        session.replaceItems(items(request.items(), Set.of(), Set.of()));
        PracticeSessionEntity saved = sessions.save(session);
        return ResponseEntity.created(URI.create("/sessions/" + saved.getId())).body(SessionBody.of(saved));
    }

    /** The sessions from one date to another, inclusive, oldest first. */
    @GetMapping
    @Transactional(readOnly = true)
    List<SessionBody> list(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return sessions.findAllByDateBetweenOrderByDateAscIdAsc(from, to).stream().map(SessionBody::of).toList();
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    SessionBody get(@PathVariable long id) {
        return SessionBody.of(find(id));
    }

    /** Replaces the items: corrections, or items added as the piper goes. */
    @PutMapping("/{id}/items")
    @Transactional
    SessionBody replaceItems(@PathVariable long id, @Valid @RequestBody @NotNull @Size(max = 50)
            List<@Valid @NotNull PlayedItemBody> items) {
        PracticeSessionEntity session = find(id);
        // What this session already holds may since have been deleted (deleting keeps the log), and
        // a correction sends it all back: those ids stay allowed here, and only here.
        Set<Long> loggedTunes = new HashSet<>();
        Set<Long> loggedSets = new HashSet<>();
        session.getItems().forEach(item -> {
            item.getTunes().forEach(tune -> loggedTunes.add(tune.getTuneId()));
            if (item.getFixedSetId() != null) {
                loggedSets.add(item.getFixedSetId());
            }
        });
        session.replaceItems(items(items, loggedTunes, loggedSets));
        return SessionBody.of(session);
    }

    /** Ticks one tune as played (or unticks it): {@code item} and {@code tune} count from 0. */
    @PatchMapping("/{id}/items/{item}/tunes/{tune}")
    @Transactional
    SessionBody markPlayed(@PathVariable long id, @PathVariable int item, @PathVariable int tune,
            @RequestBody PlayedBody body) {
        PracticeSessionEntity session = find(id);
        session.markPlayed(item, tune, body.played());
        return SessionBody.of(session);
    }

    @DeleteMapping("/{id}")
    @Transactional
    ResponseEntity<Void> delete(@PathVariable long id) {
        sessions.delete(find(id));
        return ResponseEntity.noContent().build();
    }

    private PracticeSessionEntity find(long id) {
        return sessions.findOneById(id).orElseThrow(() -> new NotFoundException("session", id));
    }

    /**
     * The items, checked: every tune and set exists (and isn't deleted), or is one of those already
     * logged in the session being corrected ({@code loggedTunes}, {@code loggedSets}).
     */
    private List<PracticeSessionEntity.NewItem> items(List<PlayedItemBody> items, Set<Long> loggedTunes,
            Set<Long> loggedSets) {
        Set<Long> tuneIds = new HashSet<>();
        items.forEach(item -> item.tunes().forEach(tune -> tuneIds.add(tune.tuneId())));
        tuneIds.removeAll(loggedTunes);
        Set<Long> found = new HashSet<>();
        tunes.findAllById(tuneIds).forEach(tune -> found.add(tune.getId()));
        for (Long id : tuneIds) {
            if (!found.contains(id)) {
                throw new IllegalArgumentException("No tune with id " + id);
            }
        }
        for (PlayedItemBody item : items) {
            if (item.fixedSetId() != null && !loggedSets.contains(item.fixedSetId())
                    && !fixedSets.existsById(item.fixedSetId())) {
                throw new IllegalArgumentException("No fixed set with id " + item.fixedSetId());
            }
        }
        return items.stream()
                .map(item -> new PracticeSessionEntity.NewItem(item.fixedSetId(), item.tunes().stream()
                        .map(tune -> new PlayedTuneValue(tune.tuneId(), tune.played())).toList()))
                .toList();
    }
}
