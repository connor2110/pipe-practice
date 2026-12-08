package io.github.connor2110.pipepractice.api.archive;

import io.github.connor2110.pipepractice.api.NotFoundException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * "Archived" (builder note 33): what the piper has archived, and archiving and restoring by kind
 * ({@code tunes}, {@code fixed-sets}, {@code formats}, {@code plans}) and id. This replaces the
 * screens' delete: only the account is truly deleted.
 */
@RestController
@RequestMapping("/archive")
class ArchiveController {

    private final Archive archive;

    ArchiveController(Archive archive) {
        this.archive = archive;
    }

    @GetMapping
    Archive.Archived list() {
        return archive.list();
    }

    @PostMapping("/{kind}/{id}")
    ResponseEntity<Void> archive(@PathVariable String kind, @PathVariable long id) {
        archive.archive(kind(kind), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{kind}/{id}/restore")
    ResponseEntity<Void> restore(@PathVariable String kind, @PathVariable long id) {
        archive.restore(kind(kind), id);
        return ResponseEntity.noContent().build();
    }

    private static Archive.Kind kind(String path) {
        return switch (path) {
            case "tunes" -> Archive.Kind.TUNE;
            case "fixed-sets" -> Archive.Kind.FIXED_SET;
            case "formats" -> Archive.Kind.FORMAT;
            case "plans" -> Archive.Kind.PLAN;
            default -> throw new NotFoundException("kind of thing to archive", path);
        };
    }
}
