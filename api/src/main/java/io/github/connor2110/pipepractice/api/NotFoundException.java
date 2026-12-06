package io.github.connor2110.pipepractice.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** A 404 for a record that doesn't exist, such as "No tune with id 7". */
public class NotFoundException extends ResponseStatusException {

    private static final long serialVersionUID = 1L;

    public NotFoundException(String what, long id) {
        this(what, String.valueOf(id));
    }

    public NotFoundException(String what, String id) {
        super(HttpStatus.NOT_FOUND, "No " + what + " with id " + id);
    }
}
