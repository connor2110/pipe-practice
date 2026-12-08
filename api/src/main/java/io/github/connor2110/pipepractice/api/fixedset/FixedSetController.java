package io.github.connor2110.pipepractice.api.fixedset;

import io.github.connor2110.pipepractice.api.NotFoundException;
import io.github.connor2110.pipepractice.api.tune.TuneEntity;
import io.github.connor2110.pipepractice.api.tune.TuneRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Fixed sets: named lists of the piper's tunes in a fixed order. A set has its own rotation flag;
 * pausing it doesn't pause its tunes.
 */
@RestController
@RequestMapping("/fixed-sets")
class FixedSetController {

    record FixedSetRequest(@NotBlank @Size(max = 200) String name,
            @NotEmpty @Size(max = 30) List<@NotNull Long> tuneIds, Boolean inRotation) {
    }

    /**
     * @param lengthSeconds how long the set takes: the total of its tunes, archived ones left out
     * @param archivedTunes its tunes that are archived (builder note 33): it's played without them
     */
    record FixedSetResponse(long id, String name, List<Long> tuneIds, boolean inRotation, int lengthSeconds,
            List<ArchivedTune> archivedTunes) {
    }

    record ArchivedTune(long id, String name) {
    }

    private final FixedSetRepository sets;
    private final TuneRepository tunes;

    FixedSetController(FixedSetRepository sets, TuneRepository tunes) {
        this.sets = sets;
        this.tunes = tunes;
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<FixedSetResponse> list() {
        Map<Long, TuneEntity> byId = tunes.findAll().stream().collect(Collectors.toMap(TuneEntity::getId, Function.identity()));
        return sets.findAllByArchivedFalseOrderById().stream().map(set -> response(set, byId)).toList();
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    FixedSetResponse get(@PathVariable long id) {
        FixedSetEntity set = find(id);
        return response(set, tunesOf(set.getTuneIds()));
    }

    @PostMapping
    @Transactional
    ResponseEntity<FixedSetResponse> add(@Valid @RequestBody FixedSetRequest request) {
        Map<Long, TuneEntity> byId = tunesOf(request.tuneIds());
        requireInUse(request.tuneIds(), List.of(), byId);
        FixedSetEntity added = sets.save(new FixedSetEntity(request.name().strip(), request.tuneIds(),
                Objects.requireNonNullElse(request.inRotation(), true)));
        return ResponseEntity.created(URI.create("/fixed-sets/" + added.getId())).body(response(added, byId));
    }

    @PutMapping("/{id}")
    @Transactional
    FixedSetResponse change(@PathVariable long id, @Valid @RequestBody FixedSetRequest request) {
        FixedSetEntity set = find(id);
        Map<Long, TuneEntity> byId = tunesOf(request.tuneIds());
        if (!set.isArchived()) {
            requireInUse(request.tuneIds(), set.getTuneIds(), byId);
        }
        // Left out, inRotation keeps the set's own: a rename never puts a paused set back in rotation.
        set.update(request.name().strip(), request.tuneIds(),
                Objects.requireNonNullElse(request.inRotation(), set.isInRotation()));
        return response(set, byId);
    }

    private FixedSetEntity find(long id) {
        return sets.findOneById(id).orElseThrow(() -> new NotFoundException("fixed set", id));
    }

    /**
     * A set in use is played without its archived tunes, and the engine can't take a set with none
     * (as Archive guards when archiving and restoring): so an archived tune can't be newly put in a
     * set, though one already there keeps its place, and at least one tune must be in use.
     */
    private static void requireInUse(List<Long> ids, List<Long> before, Map<Long, TuneEntity> byId) {
        for (Long id : ids) {
            TuneEntity tune = byId.get(id);
            if (tune.isArchived() && !before.contains(id)) {
                throw new IllegalArgumentException(tune.getName() + " is archived: restore it from Archived first");
            }
        }
        if (ids.stream().allMatch(id -> byId.get(id).isArchived())) {
            throw new IllegalArgumentException("Every tune in the set is archived: add one you play, or restore one first");
        }
    }

    /** The tunes with these ids; a 400 naming the first that doesn't exist. */
    private Map<Long, TuneEntity> tunesOf(List<Long> ids) {
        Map<Long, TuneEntity> byId = tunes.findAllById(ids).stream()
                .collect(Collectors.toMap(TuneEntity::getId, Function.identity()));
        for (Long id : ids) {
            if (!byId.containsKey(id)) {
                throw new IllegalArgumentException("No tune with id " + id);
            }
        }
        return byId;
    }

    private static FixedSetResponse response(FixedSetEntity set, Map<Long, TuneEntity> tunesById) {
        int length = set.getTuneIds().stream().map(tunesById::get).filter(tune -> !tune.isArchived())
                .mapToInt(TuneEntity::getLengthSeconds).sum();
        List<ArchivedTune> archived = set.getTuneIds().stream().map(tunesById::get).filter(TuneEntity::isArchived)
                .map(tune -> new ArchivedTune(tune.getId(), tune.getName())).toList();
        return new FixedSetResponse(set.getId(), set.getName(), set.getTuneIds(), set.isInRotation(), length, archived);
    }
}
