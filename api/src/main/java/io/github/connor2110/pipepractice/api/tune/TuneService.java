package io.github.connor2110.pipepractice.api.tune;

import io.github.connor2110.pipepractice.api.ConflictException;
import io.github.connor2110.pipepractice.api.NotFoundException;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetRepository;
import io.github.connor2110.pipepractice.api.session.PracticeSessionRepository;
import io.github.connor2110.pipepractice.api.settings.UsualLengths;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TuneService {

    private final TuneRepository tunes;
    private final FixedSetRepository fixedSets;
    private final UsualLengths usualLengths;
    private final PracticeSessionRepository sessions;

    TuneService(TuneRepository tunes, FixedSetRepository fixedSets, UsualLengths usualLengths,
            PracticeSessionRepository sessions) {
        this.tunes = tunes;
        this.fixedSets = fixedSets;
        this.usualLengths = usualLengths;
        this.sessions = sessions;
    }

    @Transactional(readOnly = true)
    public List<TuneResponse> list() {
        return tunes.findAllByOrderById().stream().map(TuneResponse::of).toList();
    }

    @Transactional(readOnly = true)
    public TuneResponse get(long id) {
        return TuneResponse.of(find(id));
    }

    @Transactional
    public TuneResponse add(TuneRequest request) {
        TuneEntity tune = new TuneEntity(request.name().strip(), request.type(),
                request.resolvedLengthSeconds(usualLengths::of, usualLengths::ofSize), request.resolvedParts(),
                request.resolvedNotes(), request.resolvedInRotation());
        return TuneResponse.of(tunes.save(tune));
    }

    @Transactional
    public TuneResponse change(long id, TuneRequest request) {
        TuneEntity tune = find(id);
        tune.update(request.name().strip(), request.type(),
                request.resolvedLengthSeconds(usualLengths::of, usualLengths::ofSize), request.resolvedParts(),
                request.resolvedNotes(), request.resolvedInRotation());
        return TuneResponse.of(tune);
    }

    /**
     * Deletes a tune, unless a fixed set has it (take it out first) or it has been played (pause it
     * instead, which keeps its history).
     */
    @Transactional
    public void delete(long id) {
        TuneEntity tune = find(id);
        List<String> sets = fixedSets.namesContainingTune(id);
        if (!sets.isEmpty()) {
            throw new ConflictException(tune.getName() + " is in " + String.join(", ", sets)
                    + ": take it out of the set first, or pause it instead");
        }
        if (sessions.hasPlayedTune(id)) {
            throw new ConflictException(tune.getName() + " has been played, so its history is in the log: "
                    + "pause it instead");
        }
        tunes.delete(tune);
    }

    private TuneEntity find(long id) {
        return tunes.findById(id).orElseThrow(() -> new NotFoundException("tune", id));
    }
}
