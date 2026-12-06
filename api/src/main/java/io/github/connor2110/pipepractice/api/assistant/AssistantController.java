package io.github.connor2110.pipepractice.api.assistant;

import io.github.connor2110.pipepractice.api.ConflictException;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The assistant, for the app's chat box (DESIGN.md, "The assistant's screens"). */
@RestController
@RequestMapping("/assistant")
class AssistantController {

    record StatusBody(boolean enabled) {
    }

    record TurnBody(@NotNull @Pattern(regexp = "user|assistant") String role, @NotBlank @Size(max = 8000) String text) {
    }

    /** A file the piper attached: its name (for its kind) and its bytes as base64. */
    record FileBody(@NotBlank @Size(max = 200) String name, @NotBlank @Size(max = 7_000_000) String data) {
    }

    /**
     * @param history what was said before in this conversation, oldest first, as the app keeps it
     * @param message the piper's new message
     * @param file optional: a tune list to read, never kept
     */
    record MessageRequest(@NotNull @Size(max = 40) List<@Valid @NotNull TurnBody> history,
            @NotBlank @Size(max = 4000) String message, @Valid FileBody file) {
    }

    /** The types the piper chose for tunes the assistant couldn't place, by name. */
    record ApplyRequest(Map<String, TuneType> chosen) {
    }

    private final Assistant assistant;
    private final Proposals proposals;

    AssistantController(Assistant assistant, Proposals proposals) {
        this.assistant = assistant;
        this.proposals = proposals;
    }

    /** Whether the assistant is on here (an API key set), so the app shows its button or not. */
    @GetMapping
    StatusBody status() {
        return new StatusBody(assistant.enabled());
    }

    @PostMapping("/messages")
    Assistant.Reply message(@Valid @RequestBody MessageRequest body) {
        if (!assistant.enabled()) {
            throw new ConflictException("The assistant isn't switched on here");
        }
        UploadedFile file = body.file() == null ? null : UploadedFile.read(body.file().name(), body.file().data());
        return assistant.answer(body.history().stream().map(turn -> new Assistant.Turn(turn.role(), turn.text())).toList(),
                body.message(), file);
    }

    /** The piper's yes to a proposal: Birl's own code makes it, and says what it did. */
    @PostMapping("/proposals/{id}/apply")
    Proposals.Done apply(@PathVariable UUID id, @RequestBody(required = false) ApplyRequest body) {
        return proposals.apply(id, body == null || body.chosen() == null ? Map.of() : body.chosen());
    }

    /** "Undo", after a change: takes back what the proposal made. */
    @PostMapping("/proposals/{id}/undo")
    Proposals.Done undo(@PathVariable UUID id) {
        return proposals.undo(id);
    }
}
