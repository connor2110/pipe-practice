package io.github.connor2110.pipepractice.api.settings;

import io.github.connor2110.pipepractice.api.Versions;
import io.github.connor2110.pipepractice.api.settings.DatesService.DateBody;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The piper's dates to be ready for, one at a time (DatesService; builder note 54). */
@RestController
@RequestMapping("/dates")
class DatesController {

    private final DatesService dates;

    DatesController(DatesService dates) {
        this.dates = dates;
    }

    @GetMapping
    List<DateBody> list() {
        return dates.list();
    }

    @PostMapping
    ResponseEntity<DateBody> add(@RequestBody DateBody body) {
        DateBody added = dates.add(body);
        return ResponseEntity.created(URI.create("/dates/" + added.id())).body(added);
    }

    @PutMapping("/{id}")
    DateBody change(@PathVariable long id, @RequestBody DateBody body,
            @RequestHeader(name = "If-Match", required = false) String ifMatch) {
        return dates.change(id, body, Versions.fromIfMatch(ifMatch));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable long id, @RequestHeader(name = "If-Match", required = false) String ifMatch) {
        dates.remove(id, Versions.fromIfMatch(ifMatch));
    }
}
