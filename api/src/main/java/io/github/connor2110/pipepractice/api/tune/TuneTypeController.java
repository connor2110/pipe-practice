package io.github.connor2110.pipepractice.api.tune;

import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The tune types, with their names and default lengths, for the app's type picker. */
@RestController
class TuneTypeController {

    /**
     * @param defaultLengthSeconds empty for a piobaireachd, which has {@code lengthChoices} instead
     * @param lengthChoices a piobaireachd's short, medium and long
     */
    record TuneTypeResponse(TuneType type, String name, Integer defaultLengthSeconds, List<LengthChoice> lengthChoices) {
    }

    record LengthChoice(PiobaireachdLength size, int lengthSeconds) {
    }

    @GetMapping("/tune-types")
    List<TuneTypeResponse> list() {
        return Arrays.stream(TuneType.values()).map(TuneTypeController::describe).toList();
    }

    private static TuneTypeResponse describe(TuneType type) {
        List<LengthChoice> choices = type == TuneType.PIOBAIREACHD
                ? Arrays.stream(PiobaireachdLength.values())
                        .map(size -> new LengthChoice(size, (int) size.length().toSeconds()))
                        .toList()
                : List.of();
        Integer defaultLength = type.defaultLength().map(Duration::toSeconds).map(Long::intValue).orElse(null);
        return new TuneTypeResponse(type, type.displayName(), defaultLength, choices);
    }
}
