package io.github.connor2110.pipepractice.api.fixedset;

import io.github.connor2110.pipepractice.api.ConflictException;
import io.github.connor2110.pipepractice.api.NotFoundException;
import io.github.connor2110.pipepractice.api.plan.SessionPlanRepository;
import io.github.connor2110.pipepractice.api.session.PracticeSessionRepository;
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
import org.springframework.web.bind.annotation.DeleteMapping;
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

    /** @param lengthSeconds how long the set takes: the total of its tunes */
    record FixedSetResponse(long id, String name, List<Long> tuneIds, boolean inRotation, int lengthSeconds) {
    }

    private final FixedSetRepository sets;
    private final TuneRepository tunes;
    private final SessionPlanRepository plans;
    private final PracticeSessionRepository sessions;

    FixedSetController(FixedSetRepository sets, TuneRepository tunes, SessionPlanRepository plans,
            PracticeSessionRepository sessions) {
        this.sets = sets;
        this.tunes = tunes;
        this.plans = plans;
        this.sessions = sessions;
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<FixedSetResponse> list() {
        Map<Long, TuneEntity> byId = tunes.findAll().stream().collect(Collectors.toMap(TuneEntity::getId, Function.identity()));
        return sets.findAllByOrderById().stream().map(set -> response(set, byId)).toList();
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
        FixedSetEntity added = sets.save(new FixedSetEntity(request.name().strip(), request.tuneIds(),
                Objects.requireNonNullElse(request.inRotation(), true)));
        return ResponseEntity.created(URI.create("/fixed-sets/" + added.getId())).body(response(added, byId));
    }

    @PutMapping("/{id}")
    @Transactional
    FixedSetResponse change(@PathVariable long id, @Valid @RequestBody FixedSetRequest request) {
        FixedSetEntity set = find(id);
        Map<Long, TuneEntity> byId = tunesOf(request.tuneIds());
        // Left out, inRotation keeps the set's own: a rename never puts a paused set back in rotation.
        set.update(request.name().strip(), request.tuneIds(),
                Objects.requireNonNullElse(request.inRotation(), set.isInRotation()));
        return response(set, byId);
    }

    @DeleteMapping("/{id}")
    @Transactional
    ResponseEntity<Void> delete(@PathVariable long id) {
        FixedSetEntity set = find(id);
        List<String> using = plans.namesUsingFixedSet(id);
        if (!using.isEmpty()) {
            throw new ConflictException("The fixed set " + set.getName() + " is used by " + String.join(", ", using)
                    + ": take it out of those plans first");
        }
        if (sessions.hasPlayedFixedSet(id)) {
            throw new ConflictException("The fixed set " + set.getName() + " has been played, so its history is in "
                    + "the log: pause it instead");
        }
        sets.delete(set);
        return ResponseEntity.noContent().build();
    }

    private FixedSetEntity find(long id) {
        return sets.findById(id).orElseThrow(() -> new NotFoundException("fixed set", id));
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
        int length = set.getTuneIds().stream().mapToInt(id -> tunesById.get(id).getLengthSeconds()).sum();
        return new FixedSetResponse(set.getId(), set.getName(), set.getTuneIds(), set.isInRotation(), length);
    }
}
