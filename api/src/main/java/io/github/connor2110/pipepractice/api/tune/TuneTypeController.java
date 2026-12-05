package io.github.connor2110.pipepractice.api.tune;

import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import io.github.connor2110.pipepractice.api.settings.UsualLengths;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The tune types, with their names and usual lengths, for the app's type picker. */
@RestController
class TuneTypeController {

    private final UsualLengths usualLengths;

    TuneTypeController(UsualLengths usualLengths) {
        this.usualLengths = usualLengths;
    }

    /**
     * @param defaultLengthSeconds the type's usual length (the piper's own, or the default); empty
     *     for a piobaireachd, which has {@code lengthChoices} instead
     * @param usualParts the parts its usual length assumes; empty for a piobaireachd
     * @param lengthChoices a piobaireachd's short, medium and long (the piper's own, or the defaults)
     */
    record TuneTypeResponse(TuneType type, String name, Integer defaultLengthSeconds, Integer usualParts,
            List<LengthChoice> lengthChoices) {
    }

    record LengthChoice(PiobaireachdLength size, int lengthSeconds) {
    }

    @GetMapping("/tune-types")
    List<TuneTypeResponse> list() {
        Map<TuneType, Integer> usual = usualLengths.all();
        List<LengthChoice> sizes = usualLengths.piobaireachd().entrySet().stream()
                .map(size -> new LengthChoice(size.getKey(), size.getValue()))
                .toList();
        return Arrays.stream(TuneType.values()).map(type -> describe(type, usual.get(type), sizes)).toList();
    }

    private static TuneTypeResponse describe(TuneType type, Integer usualLength, List<LengthChoice> sizes) {
        List<LengthChoice> choices = type == TuneType.PIOBAIREACHD ? sizes : List.of();
        Integer parts = type.usualParts().isPresent() ? type.usualParts().getAsInt() : null;
        return new TuneTypeResponse(type, type.displayName(), usualLength, parts, choices);
    }
}
