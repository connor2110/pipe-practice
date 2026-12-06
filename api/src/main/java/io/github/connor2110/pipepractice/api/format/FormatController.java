package io.github.connor2110.pipepractice.api.format;

import io.github.connor2110.pipepractice.api.ConflictException;
import io.github.connor2110.pipepractice.api.NotFoundException;
import io.github.connor2110.pipepractice.api.plan.SessionPlanRepository;
import io.github.connor2110.pipepractice.engine.model.Format;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Formats: the built-in ones (MSR, Hornpipe &amp; Jig), which can't be changed, and the piper's own.
 * Session plans refer to a format by its id: a built-in's word ("msr") or an own format's number.
 */
@RestController
@RequestMapping("/formats")
class FormatController {

    record FormatRequest(@NotBlank @Size(max = 100) String name,
            @NotEmpty @Size(max = 10) List<@NotNull TuneType> slots) {
    }

    record FormatResponse(String id, String name, List<TuneType> slots, boolean builtIn) {

        static FormatResponse of(Format format, boolean builtIn) {
            return new FormatResponse(format.id(), format.name(), format.slots(), builtIn);
        }
    }

    private final FormatRepository formats;
    private final SessionPlanRepository plans;

    FormatController(FormatRepository formats, SessionPlanRepository plans) {
        this.formats = formats;
        this.plans = plans;
    }

    /** The built-in formats, then the piper's own in the order added. */
    @GetMapping
    @Transactional(readOnly = true)
    List<FormatResponse> list() {
        return Stream.concat(
                Format.BUILT_IN.stream().map(format -> FormatResponse.of(format, true)),
                formats.findAllByOrderById().stream().map(format -> FormatResponse.of(format.toEngine(), false)))
                .toList();
    }

    @PostMapping
    @Transactional
    ResponseEntity<FormatResponse> add(@Valid @RequestBody FormatRequest request) {
        FormatEntity added = formats.save(new FormatEntity(request.name().strip(), request.slots()));
        return ResponseEntity.created(URI.create("/formats/" + added.getId()))
                .body(FormatResponse.of(added.toEngine(), false));
    }

    @PutMapping("/{id}")
    @Transactional
    FormatResponse change(@PathVariable long id, @Valid @RequestBody FormatRequest request) {
        FormatEntity format = find(id);
        format.update(request.name().strip(), request.slots());
        return FormatResponse.of(format.toEngine(), false);
    }

    @DeleteMapping("/{id}")
    @Transactional
    ResponseEntity<Void> delete(@PathVariable long id) {
        FormatEntity format = find(id);
        List<String> using = plans.namesUsingFormat(String.valueOf(id));
        if (!using.isEmpty()) {
            throw new ConflictException("The format " + format.getName() + " is used by " + String.join(", ", using)
                    + ": take it out of those plans first");
        }
        formats.delete(format);
        return ResponseEntity.noContent().build();
    }

    private FormatEntity find(long id) {
        return formats.findOneById(id).orElseThrow(() -> new NotFoundException("format", id));
    }
}
