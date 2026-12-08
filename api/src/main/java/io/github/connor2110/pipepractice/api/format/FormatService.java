package io.github.connor2110.pipepractice.api.format;

import io.github.connor2110.pipepractice.api.NotFoundException;
import io.github.connor2110.pipepractice.engine.model.Format;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Formats: the built-in ones (MSR, Hornpipe &amp; Jig), which can't be changed, and the piper's own.
 * Session plans refer to a format by its id: a built-in's word ("msr") or an own format's number.
 * The screens and the assistant (builder note 33) make and change them the same way, here.
 */
@Service
public class FormatService {

    public record FormatRequest(@NotBlank @Size(max = 100) String name,
            @NotEmpty @Size(max = 10) List<@NotNull TuneType> slots) {
    }

    public record FormatResponse(String id, String name, List<TuneType> slots, boolean builtIn) {

        static FormatResponse of(Format format, boolean builtIn) {
            return new FormatResponse(format.id(), format.name(), format.slots(), builtIn);
        }
    }

    private final FormatRepository formats;

    FormatService(FormatRepository formats) {
        this.formats = formats;
    }

    /** The built-in formats, then the piper's own in the order added. */
    @Transactional(readOnly = true)
    public List<FormatResponse> list() {
        return Stream.concat(
                Format.BUILT_IN.stream().map(format -> FormatResponse.of(format, true)),
                formats.findAllByArchivedFalseOrderById().stream().map(format -> FormatResponse.of(format.toEngine(), false)))
                .toList();
    }

    @Transactional
    public FormatResponse add(FormatRequest request) {
        FormatEntity added = formats.save(new FormatEntity(request.name().strip(), request.slots()));
        return FormatResponse.of(added.toEngine(), false);
    }

    @Transactional
    public FormatResponse change(long id, FormatRequest request) {
        FormatEntity format = find(id);
        format.update(request.name().strip(), request.slots());
        return FormatResponse.of(format.toEngine(), false);
    }

    /** One of the piper's own formats, archived or not. */
    @Transactional(readOnly = true)
    public FormatResponse get(long id) {
        return FormatResponse.of(find(id).toEngine(), false);
    }

    private FormatEntity find(long id) {
        return formats.findOneById(id).orElseThrow(() -> new NotFoundException("format", id));
    }
}
