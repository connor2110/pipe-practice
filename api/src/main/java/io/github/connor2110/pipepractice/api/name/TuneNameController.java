package io.github.connor2110.pipepractice.api.name;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Suggestions from the catalogue of well-known tune names, while a new tune's name is typed. */
@RestController
class TuneNameController {

    private final TuneNames names;

    TuneNameController(TuneNames names) {
        this.names = names;
    }

    /** {@code GET /tune-names?search=scot&limit=10}: names starting with the text first. */
    @GetMapping("/tune-names")
    List<TuneNames.Suggestion> search(@RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "10") int limit) {
        return names.search(search, limit);
    }
}
