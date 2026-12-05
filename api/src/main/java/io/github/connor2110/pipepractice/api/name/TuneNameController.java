package io.github.connor2110.pipepractice.api.name;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Suggestions from the catalogue of well-known tune names, while a new tune's name is typed. */
@RestController
class TuneNameController {

    private final TuneNames names;
    private final UnlistedTuneNames unlisted;

    TuneNameController(TuneNames names, UnlistedTuneNames unlisted) {
        this.names = names;
        this.unlisted = unlisted;
    }

    /** {@code GET /tune-names?search=scot&limit=10}: names starting with the text first. */
    @GetMapping("/tune-names")
    List<TuneNames.Suggestion> search(@RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "10") int limit) {
        return names.search(search, limit);
    }

    /**
     * {@code GET /tune-names/unlisted?limit=50}: names pipers added that the catalogue doesn't
     * have, most added first, to check and add to it (PLAN.md, "Learn from the names pipers type").
     */
    @GetMapping("/tune-names/unlisted")
    List<UnlistedTuneNames.Unlisted> unlisted(@RequestParam(defaultValue = "50") int limit) {
        return unlisted.mostAdded(limit);
    }
}
