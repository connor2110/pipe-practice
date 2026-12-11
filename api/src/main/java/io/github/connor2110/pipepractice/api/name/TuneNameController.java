package io.github.connor2110.pipepractice.api.name;

import io.github.connor2110.pipepractice.api.account.Admins;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Suggestions from the catalogue of well-known tune names, while a new tune's name is typed; and
 * the review of names pipers added that it doesn't have (PLAN.md, "Learn from the names pipers
 * type"). From release 3 the review is for an admin only (Admins): anyone else gets a 403.
 */
@RestController
class TuneNameController {

    /**
     * A name and its type, to add to the catalogue or to dismiss from the review.
     *
     * @param instead from the review: this type wins over the catalogue's others for the name
     */
    record NameBody(@NotBlank String name, @NotNull TuneType type, Boolean instead) {
    }

    private final TuneNames names;
    private final UnlistedTuneNames unlisted;
    private final Admins admins;

    TuneNameController(TuneNames names, UnlistedTuneNames unlisted, Admins admins) {
        this.names = names;
        this.unlisted = unlisted;
        this.admins = admins;
    }

    /** {@code GET /tune-names?search=scot&limit=10}: names starting with the text first. */
    @GetMapping("/tune-names")
    List<TuneNames.Suggestion> search(@RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "10") int limit) {
        return names.search(search, limit);
    }

    /** Adds a name to the catalogue from the review: 201 if added, 200 if it was there already. */
    @PostMapping("/tune-names")
    ResponseEntity<Void> add(@Valid @RequestBody NameBody body) {
        admins.require();
        return ResponseEntity.status(unlisted.addToCatalogue(body.name(), body.type(), Boolean.TRUE.equals(body.instead()))
                ? HttpStatus.CREATED : HttpStatus.OK)
                .build();
    }

    /**
     * {@code GET /tune-names/unlisted?limit=50}: names pipers added that the catalogue doesn't
     * have, most added first, to check and add to it.
     */
    @GetMapping("/tune-names/unlisted")
    List<UnlistedTuneNames.Unlisted> unlisted(@RequestParam(defaultValue = "50") int limit) {
        admins.require();
        return unlisted.mostAdded(limit);
    }

    /** Takes a name off the review: dismissed, or added under another spelling. */
    @DeleteMapping("/tune-names/unlisted")
    ResponseEntity<Void> dismiss(@Valid @RequestBody NameBody body) {
        admins.require();
        unlisted.dismiss(body.name(), body.type());
        return ResponseEntity.noContent().build();
    }

    /**
     * The names added from the review, as a CSV ({@code name,type}) to add to the private file the
     * catalogue is loaded from: otherwise they live only in the database.
     */
    @GetMapping("/tune-names/reviewed.csv")
    ResponseEntity<String> reviewed() {
        admins.require();
        StringBuilder csv = new StringBuilder("name,type\r\n");
        unlisted.addedFromReview().forEach(name -> csv.append(cell(name.name())).append(',')
                .append(name.type().name()).append("\r\n"));
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"tune-names-reviewed.csv\"")
                .body(csv.toString());
    }

    /** A CSV field, quoted when it holds a comma, a quote or a line break. */
    static String cell(String text) {
        return text.matches("(?s).*[,\"\r\n].*") ? '"' + text.replace("\"", "\"\"") + '"' : text;
    }
}
