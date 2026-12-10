package io.github.connor2110.pipepractice.api.assistant;

import io.github.connor2110.pipepractice.api.fixedset.FixedSetService;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetService.FixedSetResponse;
import io.github.connor2110.pipepractice.api.format.FormatService;
import io.github.connor2110.pipepractice.api.plan.PlanService.BlockBody;
import io.github.connor2110.pipepractice.api.settings.SettingsService;
import io.github.connor2110.pipepractice.api.settings.UsualLengths;
import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Roughly how long a plan takes, rests included, worked out as the app's plan card works it out
 * (web/src/screens/Plans.tsx, planSeconds): each block from the usual lengths, and one rest between
 * one item and the next, where a block of several tunes of one type is one item, played straight
 * through (a piobaireachd is always its own). The assistant is told this figure, so it never states
 * one of its own (builder notes 40 and 41: it counted a rest after every tune).
 */
@Service
class PlanLength {

    private final UsualLengths usual;
    private final FormatService formats;
    private final FixedSetService sets;
    private final SettingsService settings;

    PlanLength(UsualLengths usual, FormatService formats, FixedSetService sets, SettingsService settings) {
        this.usual = usual;
        this.formats = formats;
        this.sets = sets;
        this.settings = settings;
    }

    /** The plan's rough length in seconds, rests included. */
    int seconds(List<BlockBody> blocks) {
        Map<TuneType, Integer> lengths = usual.all();
        int piobaireachd = usual.piobaireachd().getOrDefault(PiobaireachdLength.MEDIUM, 0);
        List<FormatService.FormatResponse> allFormats = formats.list();
        List<FixedSetResponse> allSets = sets.list();
        int rest = Objects.requireNonNullElse(settings.get().restSeconds(), 0);
        double playing = 0;
        int items = 0;
        for (BlockBody block : blocks) {
            int count = Objects.requireNonNullElse(block.count(), 1);
            playing += one(block, lengths, piobaireachd, allFormats, allSets) * count;
            items += oneItem(block) ? 1 : count;
        }
        return (int) Math.round(playing + rest * Math.max(items - 1, 0));
    }

    private static boolean oneItem(BlockBody block) {
        return block.kind() == io.github.connor2110.pipepractice.api.plan.PlanBlock.Kind.TYPE
                && block.type() != TuneType.PIOBAIREACHD;
    }

    /** One item of the block, from the usual lengths. */
    private static double one(BlockBody block, Map<TuneType, Integer> lengths, int piobaireachd,
            List<FormatService.FormatResponse> formats, List<FixedSetResponse> sets) {
        return switch (block.kind()) {
            case FORMAT -> formats.stream().filter(format -> format.id().equals(block.format())).findFirst()
                    .map(format -> format.slots().stream().mapToInt(type -> usual(type, lengths, piobaireachd)).sum())
                    .orElse(0);
            case TYPE -> usual(block.type(), lengths, piobaireachd) * Objects.requireNonNullElse(block.size(), 1);
            case ANY_FIXED_SET -> sets.stream().filter(FixedSetResponse::inRotation)
                    .mapToInt(FixedSetResponse::lengthSeconds).average().orElse(0);
            case FIXED_SET -> sets.stream().filter(set -> Objects.equals(set.id(), block.fixedSetId())).findFirst()
                    .map(FixedSetResponse::lengthSeconds).orElse(0);
            case TIMED -> Objects.requireNonNullElse(block.minutes(), 0) * 60;
        };
    }

    private static int usual(TuneType type, Map<TuneType, Integer> lengths, int piobaireachd) {
        return type == TuneType.PIOBAIREACHD ? piobaireachd : lengths.getOrDefault(type, 0);
    }
}
