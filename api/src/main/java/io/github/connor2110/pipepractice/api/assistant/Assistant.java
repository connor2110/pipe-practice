package io.github.connor2110.pipepractice.api.assistant;

import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.BadRequestException;
import com.anthropic.errors.UnprocessableEntityException;
import com.anthropic.models.messages.Base64PdfSource;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.DocumentBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.PlainTextSource;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlockParam;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUseBlock;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

/**
 * The assistant's loop (PLAN.md release 6; DESIGN.md, "AI assistant"): the conversation goes to
 * Claude with Birl's tools; when Claude asks for a tool, Birl runs it as the signed-in piper and
 * sends the result back, until Claude answers in words. Birl runs the loop, so every action goes
 * through Birl's own checks, and the tools are the only things Claude can do.
 */
@Service
public class Assistant {

    private static final Logger LOG = LoggerFactory.getLogger(Assistant.class);

    /** What the piper is told when Claude can't be reached (DESIGN.md, "Limits and things going wrong"). */
    public static final String UNREACHABLE = "The assistant can't be reached just now. Nothing was changed. Try again "
            + "in a minute.";

    /** What the piper is told when Claude won't take the request as it is: trying again won't help. */
    public static final String REFUSED = "The assistant couldn't take that message. Nothing was changed. Try a shorter "
            + "message or a smaller file.";

    /**
     * Claude failed partway, or before it started. Nothing was changed either way; the usage so far
     * says whether Claude was reached (and paid for) first, for the allowance.
     */
    public static final class Stopped extends ResponseStatusException {

        private static final long serialVersionUID = 1L;

        private final transient Usage usage;

        Stopped(HttpStatus status, String reason, Usage usage, Throwable cause) {
            super(status, reason, cause);
            this.usage = usage;
        }

        /** Tokens Claude used before it failed: none if it never answered. */
        public Usage usage() {
            return usage;
        }

        /** Whether Claude answered at least once before it failed. */
        public boolean reachedClaude() {
            return usage.steps() > 0;
        }
    }

    /** At most this many trips to Claude for one message, so one request can't run on. */
    static final int MAX_STEPS = 8;

    /**
     * The assistant's instructions (builder note 29), in plain text files in the repo, so they can be
     * read and changed without touching the code: its rules and the guide to plans, always; and the
     * guide to importing a tune list, with worked examples, only with a file.
     */
    static final String SYSTEM = resource("assistant/instructions.md");
    static final String IMPORT_GUIDE = resource("assistant/import-guide.md");
    /** The guide to the dates in a calendar the piper sent (builder note 54): only with a file, like the import guide. */
    static final String CALENDAR_GUIDE = resource("assistant/calendar-guide.md");

    private static String resource(String path) {
        try {
            return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8).strip();
        } catch (IOException missing) {
            throw new UncheckedIOException("The assistant's instructions are missing: " + path, missing);
        }
    }

    /** What the piper and the assistant said before, as the app keeps it: who, and the words. */
    public record Turn(String role, String text) {
    }

    /**
     * Tokens used for one message, from the API's own figures, for the allowance and the model test.
     * Input is the uncached part; the prompt cache's writes and reads are counted apart, as they're
     * priced apart (a write a quarter more than input, a read a tenth of it).
     */
    public record Usage(long inputTokens, long outputTokens, int steps, long cacheWriteTokens, long cacheReadTokens) {

        public Usage(long inputTokens, long outputTokens, int steps) {
            this(inputTokens, outputTokens, steps, 0, 0);
        }
    }

    /**
     * @param stoppedEarly true when the answer is Birl's, not Claude's: too many steps, or declined
     * @param proposals changes proposed in answering, for the piper to confirm (none is made yet)
     */
    public record Reply(String text, Usage usage, boolean stoppedEarly, List<Proposals.Proposal> proposals) {
    }

    private final ObjectProvider<AssistantModel> model;
    private final Map<String, AssistantTool> tools;
    private final ObjectMapper json;
    private final String modelId;

    Assistant(ObjectProvider<AssistantModel> model, List<AssistantTool> tools, ObjectMapper json,
            @Value("${BIRL_ASSISTANT_MODEL:claude-haiku-5-5}") String modelId) {
        this.model = model;
        this.tools = tools.stream().collect(Collectors.toMap(tool -> tool.definition().name(), Function.identity()));
        this.json = json;
        this.modelId = modelId;
    }

    /** Whether the server has a key for Claude; without one the assistant is off. */
    public boolean enabled() {
        return model.getIfAvailable() != null;
    }

    /** The piper's message, answered: Claude using the tools as it needs, then its words. */
    public Reply answer(List<Turn> history, String message) {
        return answer(history, message, null);
    }

    /**
     * The same, with a file the piper sent (a tune list), which goes to Claude with the message as
     * a document: a PDF as it is, anything else as its text. The file isn't kept.
     */
    public Reply answer(List<Turn> history, String message, UploadedFile file) {
        AssistantModel claude = model.getIfAvailable();
        if (claude == null) {
            throw new IllegalStateException("The assistant isn't switched on here");
        }
        // The instructions and the tools are the same for every message: one cache breakpoint on the
        // instructions (the tools come before them), and automatic caching for the conversation,
        // which each step of the loop sends again. Today's date and the import guide come after the
        // breakpoint, so the date changing and the guide going only with a file leave it as it is.
        List<TextBlockParam> system = new ArrayList<>();
        system.add(TextBlockParam.builder().text(SYSTEM).cacheControl(CacheControlEphemeral.builder().build()).build());
        // Today's date, after the breakpoint so the cached part stays the same: without it, "log 1
        // December" was logged in the wrong year (model test, 8 Dec 2026).
        system.add(TextBlockParam.builder().text("Today is " + java.time.LocalDate.now(AssistantAllowance.UK)
                .format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", java.util.Locale.UK)) + ".").build());
        if (file != null) {
            system.add(TextBlockParam.builder().text(IMPORT_GUIDE).build());
            system.add(TextBlockParam.builder().text(CALENDAR_GUIDE).build());
        }
        MessageCreateParams.Builder request = MessageCreateParams.builder()
                .model(modelId)
                .maxTokens(16000L)
                .systemOfTextBlockParams(system)
                .cacheControl(CacheControlEphemeral.builder().build());
        tools.values().stream()
                .map(AssistantTool::definition)
                .sorted((a, b) -> a.name().compareTo(b.name())) // A stable order, so the prompt caches.
                .forEach(request::addTool);
        for (Turn turn : history) {
            if ("assistant".equals(turn.role())) {
                request.addAssistantMessage(turn.text());
            } else {
                request.addUserMessage(turn.text());
            }
        }
        if (file == null) {
            request.addUserMessage(message);
        } else {
            DocumentBlockParam document = DocumentBlockParam.builder()
                    .source(file.isPdf()
                            ? DocumentBlockParam.Source.ofBase64(Base64PdfSource.builder()
                                    .data(Base64.getEncoder().encodeToString(file.pdf())).build())
                            : DocumentBlockParam.Source.ofText(PlainTextSource.builder().data(file.text()).build()))
                    .title(file.name())
                    .build();
            request.addUserMessageOfContentBlockParams(List.of(
                    ContentBlockParam.ofDocument(document),
                    ContentBlockParam.ofText(TextBlockParam.builder().text(message).build())));
        }
        List<Proposals.Proposal> proposed = new ArrayList<>();

        long input = 0;
        long output = 0;
        long cacheWrite = 0;
        long cacheRead = 0;
        for (int step = 1; step <= MAX_STEPS; step++) {
            Message response;
            // Each call to Claude timed, by how it went (builder note 51, C).
            io.micrometer.core.instrument.Timer.Sample timed = io.micrometer.core.instrument.Timer.start();
            String outcome = "refused";
            try {
                response = claude.send(request.build());
                outcome = "ok";
            } catch (BadRequestException | UnprocessableEntityException refused) {
                // Claude won't take this request as it is (too long, a file too large): the same
                // again would fail the same way. Anything proposed is only a proposal.
                LOG.warn("Claude refused the request", refused);
                throw new Stopped(HttpStatus.UNPROCESSABLE_CONTENT, REFUSED, new Usage(input, output, step - 1, cacheWrite, cacheRead), refused);
            } catch (AnthropicException unreachable) {
                // Down, overloaded, rate-limited, or refusing Birl's key: the piper can only try
                // again. Anything proposed so far is only a proposal, so nothing was changed.
                LOG.warn("Claude couldn't be reached", unreachable);
                outcome = "unreachable";
                throw new Stopped(HttpStatus.SERVICE_UNAVAILABLE, UNREACHABLE, new Usage(input, output, step - 1, cacheWrite, cacheRead), unreachable);
            } finally {
                timed.stop(io.micrometer.core.instrument.Metrics.timer("birl.assistant.claude", "outcome", outcome));
            }
            input += response.usage().inputTokens();
            output += response.usage().outputTokens();
            cacheWrite += response.usage().cacheCreationInputTokens().orElse(0L);
            cacheRead += response.usage().cacheReadInputTokens().orElse(0L);
            Usage usage = new Usage(input, output, step, cacheWrite, cacheRead);
            Optional<StopReason> stop = response.stopReason();
            if (stop.isPresent() && stop.get().equals(StopReason.REFUSAL)) {
                return steps(new Reply("I can't help with that. I can only help with Birl: your tunes, sets, plans and settings.",
                        usage, true, List.copyOf(proposed)));
            }
            List<ToolUseBlock> calls = response.content().stream().flatMap(block -> block.toolUse().stream()).toList();
            if (calls.isEmpty()) {
                return steps(new Reply(text(response), usage, false, List.copyOf(proposed)));
            }
            // Claude's turn as it came (its thinking included), then every result in one message.
            request.addMessage(response);
            List<ContentBlockParam> results = new ArrayList<>();
            for (ToolUseBlock call : calls) {
                results.add(ContentBlockParam.ofToolResult(run(call, proposed)));
            }
            request.addUserMessageOfContentBlockParams(results);
        }
        return steps(new Reply("That needed more steps than I can take for one message. Nothing was changed. "
                + "Try asking for less at once.", new Usage(input, output, MAX_STEPS, cacheWrite, cacheRead), true,
                List.copyOf(proposed)));
    }

    /**
     * One tool call, run as the piper: its result, or what was wrong, for Claude to read. A
     * proposal is also kept for the reply, so the app can show it for the piper to confirm.
     */
    private ToolResultBlockParam run(ToolUseBlock call, List<Proposals.Proposal> proposed) {
        ToolResultBlockParam.Builder result = ToolResultBlockParam.builder().toolUseId(call.id());
        AssistantTool tool = tools.get(call.name());
        if (tool == null) {
            return result.content("There is no tool called " + call.name()).isError(true).build();
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> input = call._input().convert(Map.class);
            Object out = tool.run(input == null ? Map.of() : input);
            if (out instanceof Proposals.Proposal proposal) {
                // The same proposal again in one message (the model test's log-night: the same night
                // twice, then "confirm only one"; builder note 49) is shown once: the second goes.
                if (proposed.stream().anyMatch(earlier -> same(earlier, proposal))) {
                    return result.content("This is the same as a proposal you already sent in this message, so it "
                            + "wasn't sent again: the piper sees it once. Don't mention it.").build();
                }
                // One tune proposal per message: a second replaces the first, so a model that sent
                // its proposal too early (one tune, then the rest; builder note 31) mends it, and
                // the piper sees only the last. The first is never shown, so never applied.
                boolean replaced = proposal.tunes() != null && proposed.removeIf(earlier -> earlier.tunes() != null);
                // A plan proposed again in the same message (resized, say) replaces the one before it.
                boolean planReplaced = proposal.plan() != null && proposed.removeIf(earlier -> earlier.plan() != null
                        && java.util.Objects.equals(earlier.plan().planId(), proposal.plan().planId())
                        && earlier.plan().plan().name().strip().equalsIgnoreCase(proposal.plan().plan().name().strip()));
                proposed.add(proposal);
                String note = "Nothing is saved yet. The piper sees this and confirms it in the app; tell them what it "
                        + "holds in a sentence, including any that need a type, and don't ask them to confirm in words.";
                List<String> toPick = proposal.tunes() == null ? List.of() : proposal.tunes().tunes().stream()
                        .filter(tune -> tune.source() == TuneImport.Source.CHOOSE)
                        .map(tune -> tune.name() + " (" + tune.choices().stream()
                                .map(choice -> choice.type() + (choice.from().equals("LIST") ? " in the list" : " in the catalogue"))
                                .collect(Collectors.joining(", ")) + ")")
                        .toList();
                if (!toPick.isEmpty()) {
                    note += " The list and Birl's catalogue disagree on these, so the piper picks: " + String.join("; ", toPick)
                            + ". Name each with both types and ask which they want. When they say, propose the whole "
                            + "list again with their type and typeFromPiper true.";
                }
                if (proposal.plan() != null && proposal.plan().roughSeconds() != null) {
                    int seconds = proposal.plan().roughSeconds();
                    note += " The piper's card says it takes about " + seconds / 60 + ":" + String.format("%02d", seconds % 60)
                            + " with rests: a rest comes between one item and the next, and a block of several tunes "
                            + "of one type is one item, played straight through. Give that figure if you give one; "
                            + "never work out your own. If it's more than three minutes off the length asked for, "
                            + "propose the plan again with the same name, resized: that replaces this one"
                            + (planReplaced ? " (as this one replaced the last)." : ".");
                }
                if (proposal.tunes() != null) {
                    // The card's own figures, so the words match it: the model once said "27 tunes"
                    // over a card adding 29, and told the piper about a call that had failed (the
                    // demo, 11 Dec 2026).
                    int adding = proposal.tunes().tunes().size();
                    int have = proposal.tunes().alreadyHave() == null ? 0 : proposal.tunes().alreadyHave().size();
                    note += " The card adds " + adding + (adding == 1 ? " tune" : " tunes")
                            + (have > 0 ? " and leaves out " + have + " the piper already has" : "")
                            + ": give those figures, never your own count. Don't mention a call that failed or a "
                            + "proposal this one replaced: the piper sees only this card.";
                    note += (replaced ? " It replaces your earlier tune proposal in this message, which the piper won't see."
                            : "") + " If any tune from the list is missing from it, call propose_tunes again with the whole "
                            + "list: that replaces this one. Never ask the piper whether to send the rest.";
                }
                return result.content(json.writeValueAsString(Map.of("proposal", proposal, "note", note))).build();
            }
            return result.content(json.writeValueAsString(out)).build();
        } catch (IllegalArgumentException wrong) {
            return result.content(wrong.getMessage()).isError(true).build();
        } catch (ResponseStatusException refused) {
            // Birl's own refusal (a 404 or 409 from a service): its sentence, for Claude to act on.
            return result.content(refused.getReason() == null ? "Birl refused that" : refused.getReason()).isError(true)
                    .build();
        } catch (RuntimeException broken) {
            // Anything else is Birl's fault, not the input's: logged, and Claude told so, so the
            // conversation carries on rather than ending in a server error.
            LOG.warn("The assistant's tool {} failed", call.name(), broken);
            return result.content("That didn't work: Birl hit a problem. Nothing was changed.").isError(true).build();
        }
    }

    /** Whether two proposals would show the piper the same card: everything but their ids alike. */
    static boolean same(Proposals.Proposal a, Proposals.Proposal b) {
        return java.util.Objects.equals(a.kind(), b.kind()) && java.util.Objects.equals(a.tunes(), b.tunes())
                && java.util.Objects.equals(a.plan(), b.plan()) && java.util.Objects.equals(a.rotation(), b.rotation())
                && java.util.Objects.equals(a.changes(), b.changes()) && java.util.Objects.equals(a.change(), b.change())
                && java.util.Objects.equals(a.tonight(), b.tonight()) && java.util.Objects.equals(a.dates(), b.dates());
    }

    /** Notes how many calls to Claude one message took (builder note 51, C), and passes the reply on. */
    private static Reply steps(Reply reply) {
        io.micrometer.core.instrument.Metrics.summary("birl.assistant.steps").record(reply.usage().steps());
        return reply;
    }

    private static String text(Message response) {
        return response.content().stream()
                .map(ContentBlock::text)
                .flatMap(Optional::stream)
                .map(block -> block.text())
                .collect(Collectors.joining("\n\n"))
                .strip();
    }
}
