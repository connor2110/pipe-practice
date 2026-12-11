package io.github.connor2110.pipepractice.api.tune;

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

/** The piper's tunes. */
@RestController
@RequestMapping("/tunes")
class TuneController {

    private final TuneService tunes;

    TuneController(TuneService tunes) {
        this.tunes = tunes;
    }

    /** Every tune, in the order added. */
    @GetMapping
    List<TuneResponse> list() {
        return tunes.list();
    }

    @GetMapping("/{id}")
    TuneResponse get(@PathVariable long id) {
        return tunes.get(id);
    }

    @PostMapping
    ResponseEntity<TuneResponse> add(@Valid @RequestBody TuneRequest request) {
        TuneResponse added = tunes.add(request);
        return ResponseEntity.created(URI.create("/tunes/" + added.id())).body(added);
    }

    @PutMapping("/{id}")
    TuneResponse change(@PathVariable long id, @Valid @RequestBody TuneRequest request,
            @org.springframework.web.bind.annotation.RequestHeader(name = "If-Match", required = false) String ifMatch) {
        return tunes.change(id, request, io.github.connor2110.pipepractice.api.Versions.fromIfMatch(ifMatch));
    }
}
