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
     * @param lengthChoices a piobaireachd's short, medium and long
     */
    record TuneTypeResponse(TuneType type, String name, Integer defaultLengthSeconds, List<LengthChoice> lengthChoices) {
    }

    record LengthChoice(PiobaireachdLength size, int lengthSeconds) {
    }

    @GetMapping("/tune-types")
    List<TuneTypeResponse> list() {
        Map<TuneType, Integer> usual = usualLengths.all();
        return Arrays.stream(TuneType.values()).map(type -> describe(type, usual.get(type))).toList();
    }

    private static TuneTypeResponse describe(TuneType type, Integer usualLength) {
        List<LengthChoice> choices = type == TuneType.PIOBAIREACHD
                ? Arrays.stream(PiobaireachdLength.values())
                        .map(size -> new LengthChoice(size, (int) size.length().toSeconds()))
                        .toList()
                : List.of();
        return new TuneTypeResponse(type, type.displayName(), usualLength, choices);
    }
}
