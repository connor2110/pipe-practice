package io.github.connor2110.pipepractice.api.assistant;

import io.github.connor2110.pipepractice.api.ConflictException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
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

    /**
     * @param history what was said before in this conversation, oldest first, as the app keeps it
     * @param message the piper's new message
     */
    record MessageRequest(@NotNull @Size(max = 40) List<@Valid @NotNull TurnBody> history,
            @NotBlank @Size(max = 4000) String message) {
    }

    private final Assistant assistant;

    AssistantController(Assistant assistant) {
        this.assistant = assistant;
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
        return assistant.answer(body.history().stream().map(turn -> new Assistant.Turn(turn.role(), turn.text())).toList(),
                body.message());
    }
}
