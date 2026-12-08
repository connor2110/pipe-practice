package io.github.connor2110.pipepractice.api.session;

import io.github.connor2110.pipepractice.api.session.SessionLog.PlayedBody;
import io.github.connor2110.pipepractice.api.session.SessionLog.PlayedItemBody;
import io.github.connor2110.pipepractice.api.session.SessionLog.SessionBody;
import io.github.connor2110.pipepractice.api.session.SessionLog.SessionRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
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
 * The practice log (SessionLog): started when the app starts a session, ticked as the piper goes
 * ({@code PATCH}), corrected at the end ({@code PUT}).
 */
@RestController
@RequestMapping("/sessions")
class SessionController {

    private final SessionLog log;

    SessionController(SessionLog log) {
        this.log = log;
    }

    /**
     * Starts a session in the log. With an {@code Idempotency-Key}, a repeat of the same start
     * (the app retrying after its connection dropped before the answer came) gets the session
     * already started, {@code 200} rather than {@code 201}, instead of logging a second one.
     */
    @PostMapping
    ResponseEntity<SessionBody> start(@Valid @RequestBody SessionRequest request,
            @RequestHeader(name = "Idempotency-Key", required = false) String key) {
        SessionLog.Started started = log.start(request, key);
        return started.created()
                ? ResponseEntity.created(URI.create("/sessions/" + started.session().id())).body(started.session())
                : ResponseEntity.ok(started.session());
    }

    /** The sessions from one date to another, inclusive, oldest first. */
    @GetMapping
    List<SessionBody> list(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return log.list(from, to);
    }

    @GetMapping("/{id}")
    SessionBody get(@PathVariable long id) {
        return log.get(id);
    }

    /** Replaces the items: corrections, or items added as the piper goes. */
    @PutMapping("/{id}/items")
    SessionBody replaceItems(@PathVariable long id, @Valid @RequestBody @NotNull @Size(max = 50)
            List<@Valid @NotNull PlayedItemBody> items) {
        return log.replaceItems(id, items);
    }

    /** Ticks one tune as played (or unticks it): {@code item} and {@code tune} count from 0. */
    @PatchMapping("/{id}/items/{item}/tunes/{tune}")
    SessionBody markPlayed(@PathVariable long id, @PathVariable int item, @PathVariable int tune,
            @RequestBody PlayedBody body) {
        return log.markPlayed(id, item, tune, body.played());
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Void> delete(@PathVariable long id) {
        log.delete(id);
        return ResponseEntity.noContent().build();
    }
}
