package io.github.connor2110.pipepractice.api.assistant;

import io.github.connor2110.pipepractice.api.ConflictException;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** The assistant, for the app's chat box (DESIGN.md, "The assistant's screens"). */
@RestController
@RequestMapping("/assistant")
class AssistantController {

    private static final Logger LOG = LoggerFactory.getLogger(AssistantController.class);

    /**
     * @param allowance this month's messages, when the assistant is on
     * @param sharedLists how many tune lists the piper has shared, for Settings' "Delete" link
     */
    record StatusBody(boolean enabled, AssistantAllowance.Allowance allowance, int sharedLists) {
    }

    /** The assistant's reply, with what's left of the month's allowance after it. */
    record MessageReply(String text, Assistant.Usage usage, boolean stoppedEarly, List<Proposals.Proposal> proposals,
            AssistantAllowance.Allowance allowance) {
    }

    /**
     * @param proposals for an assistant turn, the proposals the app showed with it, and whether the
     *     piper said no to each: Birl tells the assistant what they were and what the piper did
     */
    record TurnBody(@NotNull @Pattern(regexp = "user|assistant") String role, @NotBlank @Size(max = 8000) String text,
            @Size(max = 20) List<@Valid @NotNull ShownBody> proposals) {
    }

    record ShownBody(@NotNull java.util.UUID id, boolean declined) {
    }

    /** A file the piper attached: its name (for its kind) and its bytes as base64. */
    record FileBody(@NotBlank @Size(max = 200) String name, @NotBlank @Size(max = 7_000_000) String data) {
    }

    /**
     * @param history what was said before in this conversation, oldest first, as the app keeps it
     * @param message the piper's new message
     * @param file optional: a tune list to read, not kept unless the piper shares it
     * @param share optional: true when the piper ticked "Share this list to help improve Birl";
     *     then the file is kept with what the assistant made of it (SharedTuneLists)
     */
    record MessageRequest(@NotNull @Size(max = 40) List<@Valid @NotNull TurnBody> history,
            @NotBlank @Size(max = 4000) String message, @Valid FileBody file, Boolean share) {
    }

    /** How many shared lists were deleted. */
    record DeletedBody(int deleted) {
    }

    /**
     * Whether a file the piper ticked "Share this list" for is kept: only a tune list (Connor, 8 Dec
     * 2026), so only when the answer proposed tunes. A calendar can hold other people's names and
     * places, so it's never kept: not a calendar file (.ics), and not a file the answer proposed
     * dates from, even with tunes in it (builder note 54).
     */
    static boolean sharedAsATuneList(UploadedFile file, Assistant.Reply reply) {
        boolean tunes = reply.proposals().stream().anyMatch(proposal -> proposal.tunes() != null);
        boolean dates = reply.proposals().stream().anyMatch(proposal -> proposal.dates() != null);
        return tunes && !dates && !file.name().toLowerCase(Locale.ROOT).endsWith(".ics");
    }

    /**
     * What the piper chose on a card.
     *
     * @param chosen the types picked for tunes the assistant couldn't place, by name
     * @param dates the dates left ticked on a card of dates, by their places on it; left out, the
     *     card as proposed (builder note 54)
     */
    record ApplyRequest(Map<String, TuneType> chosen, java.util.Set<Integer> dates) {
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM", Locale.UK);

    private final Assistant assistant;
    private final Proposals proposals;
    private final AssistantAllowance allowance;
    private final SharedTuneLists shared;
    private final io.github.connor2110.pipepractice.api.account.RateLimits limits;
    private final io.github.connor2110.pipepractice.api.account.CurrentAccount current;

    AssistantController(Assistant assistant, Proposals proposals, AssistantAllowance allowance, SharedTuneLists shared,
            io.github.connor2110.pipepractice.api.account.RateLimits limits,
            io.github.connor2110.pipepractice.api.account.CurrentAccount current) {
        this.assistant = assistant;
        this.proposals = proposals;
        this.allowance = allowance;
        this.shared = shared;
        this.limits = limits;
        this.current = current;
    }

    /** Settings' "Delete the tune lists I've shared": all of them, at once. Works with the assistant off too. */
    @DeleteMapping("/shared-lists")
    DeletedBody deleteSharedLists() {
        return new DeletedBody(shared.deleteAll());
    }

    /**
     * Whether the assistant is on here (an API key set), so the app shows its button or not; and,
     * when it is, the piper's allowance this month.
     */
    @GetMapping
    StatusBody status() {
        return on() ? new StatusBody(true, allowance.current(), shared.count()) : new StatusBody(false, null, shared.count());
    }

    /**
     * The piper's message, answered. It takes one of the month's messages (none left is a 429,
     * saying when they start again); one that never reached Claude is given back, and one that did
     * is kept, with what it used, whatever failed after. The file is read
     * first, so one Birl can't read costs nothing. One message at a time for each piper (builder note
     * 51, A): another sent while the assistant is still answering is refused (a 429) before it takes
     * from the monthly allowance.
     */
    @PostMapping("/messages")
    MessageReply message(@Valid @RequestBody MessageRequest body) {
        long account = current.id();
        if (!limits.startAsking(account)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    io.github.connor2110.pipepractice.api.account.RateLimits.ASSISTANT_BUSY);
        }
        try {
            return answer(body);
        } finally {
            limits.doneAsking(account);
        }
    }

    private MessageReply answer(MessageRequest body) {
        if (!on()) {
            throw new ConflictException("The assistant isn't switched on here");
        }
        UploadedFile file = body.file() == null ? null : UploadedFile.read(body.file().name(), body.file().data());
        LocalDate month = allowance.take().orElseThrow(() -> {
            AssistantAllowance.Allowance now = allowance.current();
            return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "You've used this month's " + now.limit()
                    + " messages. They start again on " + DAY.format(now.startsAgain()) + ".");
        });
        Assistant.Reply reply;
        try {
            reply = assistant.answer(body.history().stream().map(this::turn).toList(), body.message(), file);
        } catch (Assistant.Stopped stopped) {
            // Given back only if Claude never answered: once it has, the message is used and its
            // tokens were paid for, so they're counted, whatever failed after.
            if (stopped.reachedClaude()) {
                allowance.spent(month, stopped.usage());
            } else {
                allowance.giveBack(month);
            }
            throw stopped;
        }
        allowance.spent(month, reply.usage());
        if (file != null && Boolean.TRUE.equals(body.share()) && sharedAsATuneList(file, reply)) {
            // A copy for improving Birl, kept on the side: if it can't be kept, the piper still
            // gets the answer they've used a message on.
            try {
                shared.keep(file, reply);
            } catch (RuntimeException notKept) {
                LOG.warn("A shared tune list couldn't be kept", notKept);
            }
        }
        return new MessageReply(reply.text(), reply.usage(), reply.stoppedEarly(), reply.proposals(), allowance.current());
    }

    /**
     * A turn as the assistant sees it: an assistant turn that showed proposals ends with Birl's own
     * line saying what each was and what the piper did with it (builder notes 40 and 41).
     */
    private Assistant.Turn turn(TurnBody turn) {
        if (!"assistant".equals(turn.role()) || turn.proposals() == null || turn.proposals().isEmpty()) {
            return new Assistant.Turn(turn.role(), turn.text());
        }
        return new Assistant.Turn(turn.role(), proposals.record(turn.proposals().stream()
                .map(one -> new Proposals.Shown(one.id(), one.declined())).toList())
                .map(line -> turn.text() + "\n\n" + line).orElse(turn.text()));
    }

    /** On here: a key for Claude, and an allowance of at least one message (0 switches it off). */
    private boolean on() {
        return assistant.enabled() && allowance.limit() > 0;
    }

    /** The piper's yes to a proposal: Birl's own code makes it, and says what it did. */
    @PostMapping("/proposals/{id}/apply")
    Proposals.Done apply(@PathVariable UUID id, @RequestBody(required = false) ApplyRequest body) {
        return proposals.apply(id, body == null || body.chosen() == null ? Map.of() : body.chosen(),
                body == null ? null : body.dates());
    }

    /** "Undo", after a change: takes back what the proposal made. */
    @PostMapping("/proposals/{id}/undo")
    Proposals.Done undo(@PathVariable UUID id) {
        return proposals.undo(id);
    }
}
