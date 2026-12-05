package io.github.connor2110.pipepractice.api.tune;

import io.github.connor2110.pipepractice.api.NotFoundException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TuneService {

    private final TuneRepository tunes;

    TuneService(TuneRepository tunes) {
        this.tunes = tunes;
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
        TuneEntity tune = new TuneEntity(request.name().strip(), request.type(), request.resolvedLengthSeconds(),
                request.resolvedNotes(), request.resolvedInRotation());
        return TuneResponse.of(tunes.save(tune));
    }

    @Transactional
    public TuneResponse change(long id, TuneRequest request) {
        TuneEntity tune = find(id);
        tune.update(request.name().strip(), request.type(), request.resolvedLengthSeconds(), request.resolvedNotes(),
                request.resolvedInRotation());
        return TuneResponse.of(tune);
    }

    @Transactional
    public void delete(long id) {
        tunes.delete(find(id));
    }

    private TuneEntity find(long id) {
        return tunes.findById(id).orElseThrow(() -> new NotFoundException("tune", id));
    }
}
