package io.github.connor2110.pipepractice.api.fixedset;

import io.github.connor2110.pipepractice.api.fixedset.FixedSetService.FixedSetRequest;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetService.FixedSetResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Fixed sets (FixedSetService). */
@RestController
@RequestMapping("/fixed-sets")
class FixedSetController {

    private final FixedSetService sets;

    FixedSetController(FixedSetService sets) {
        this.sets = sets;
    }

    @GetMapping
    List<FixedSetResponse> list() {
        return sets.list();
    }

    @GetMapping("/{id}")
    FixedSetResponse get(@PathVariable long id) {
        return sets.get(id);
    }

    @PostMapping
    ResponseEntity<FixedSetResponse> add(@Valid @RequestBody FixedSetRequest request) {
        FixedSetResponse added = sets.add(request);
        return ResponseEntity.created(URI.create("/fixed-sets/" + added.id())).body(added);
    }

    @PutMapping("/{id}")
    FixedSetResponse change(@PathVariable long id, @Valid @RequestBody FixedSetRequest request,
            @org.springframework.web.bind.annotation.RequestHeader(name = "If-Match", required = false) String ifMatch) {
        return sets.change(id, request, io.github.connor2110.pipepractice.api.Versions.fromIfMatch(ifMatch));
    }
}
