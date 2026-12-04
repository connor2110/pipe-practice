package io.github.connor2110.pipepractice.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** A 409: the change would break something that uses this record, such as deleting a tune in a set. */
public class ConflictException extends ResponseStatusException {

    private static final long serialVersionUID = 1L;

    public ConflictException(String reason) {
        super(HttpStatus.CONFLICT, reason);
    }
}
