package io.github.connor2110.pipepractice.api.format;

import io.github.connor2110.pipepractice.api.format.FormatService.FormatRequest;
import io.github.connor2110.pipepractice.api.format.FormatService.FormatResponse;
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

/** Formats (FormatService): the built-in ones, which can't be changed, and the piper's own. */
@RestController
@RequestMapping("/formats")
class FormatController {

    private final FormatService formats;

    FormatController(FormatService formats) {
        this.formats = formats;
    }

    /** The built-in formats, then the piper's own in the order added. */
    @GetMapping
    List<FormatResponse> list() {
        return formats.list();
    }

    @PostMapping
    ResponseEntity<FormatResponse> add(@Valid @RequestBody FormatRequest request) {
        FormatResponse added = formats.add(request);
        return ResponseEntity.created(URI.create("/formats/" + added.id())).body(added);
    }

    @PutMapping("/{id}")
    FormatResponse change(@PathVariable long id, @Valid @RequestBody FormatRequest request,
            @org.springframework.web.bind.annotation.RequestHeader(name = "If-Match", required = false) String ifMatch) {
        return formats.change(id, request, io.github.connor2110.pipepractice.api.Versions.fromIfMatch(ifMatch));
    }
}
