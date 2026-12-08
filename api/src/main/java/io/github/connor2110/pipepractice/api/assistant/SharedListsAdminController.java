package io.github.connor2110.pipepractice.api.assistant;

import io.github.connor2110.pipepractice.api.NotFoundException;
import io.github.connor2110.pipepractice.api.account.Admins;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The tune lists pipers chose to share (V21), for the admin to read and improve imports by
 * (Connor, 8 Dec 2026). Every piper's, newest first, without who shared them: what the list held
 * and what the assistant made of it is what matters. The admin's alone (Admins).
 */
@RestController
@RequestMapping("/admin/shared-lists")
class SharedListsAdminController {

    /**
     * @param text the list as Birl read it; null for a PDF, which comes whole from {@code /file}
     * @param proposals what the assistant proposed, as JSON
     */
    record SharedList(long id, OffsetDateTime sharedAt, String fileName, boolean pdf, String text, String reply,
            String proposals) {
    }

    private final JdbcTemplate jdbc;
    private final Admins admins;

    SharedListsAdminController(JdbcTemplate jdbc, Admins admins) {
        this.jdbc = jdbc;
        this.admins = admins;
    }

    @GetMapping
    List<SharedList> list() {
        admins.require();
        return jdbc.query("SELECT id, shared_at, file_name, pdf IS NOT NULL, text, reply, proposals FROM shared_tune_list "
                + "ORDER BY shared_at DESC, id DESC", (row, i) -> new SharedList(row.getLong(1),
                        row.getObject(2, OffsetDateTime.class), row.getString(3), row.getBoolean(4), row.getString(5),
                        row.getString(6), row.getString(7)));
    }

    /** The file itself: a PDF as sent, or the text as Birl read it. */
    @GetMapping("/{id}/file")
    ResponseEntity<byte[]> file(@PathVariable long id) {
        admins.require();
        record File(String name, byte[] pdf, String text) {
        }
        File file = jdbc.query("SELECT file_name, pdf, text FROM shared_tune_list WHERE id = ?",
                (row, i) -> new File(row.getString(1), row.getBytes(2), row.getString(3)), id)
                .stream().findFirst().orElseThrow(() -> new NotFoundException("shared list", id));
        boolean pdf = file.pdf() != null;
        return ResponseEntity.ok()
                .contentType(pdf ? MediaType.APPLICATION_PDF : new MediaType("text", "plain", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(pdf ? file.name() : file.name() + ".txt", StandardCharsets.UTF_8).build().toString())
                .body(pdf ? file.pdf() : file.text().getBytes(StandardCharsets.UTF_8));
    }
}
