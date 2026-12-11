package io.github.connor2110.pipepractice.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns the engine's IllegalArgumentException (bad input, with a message a person can act on)
 * into a 400 Problem Details response. Spring already does this for failed validation.
 */
@RestControllerAdvice
class ApiErrors {

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badInput(IllegalArgumentException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    /**
     * Two saves of one thing at the same moment, the second made from the version the first
     * replaced: as a change from an older version (Versions), a 409, and the second isn't saved.
     */
    @ExceptionHandler({org.springframework.dao.OptimisticLockingFailureException.class,
        jakarta.persistence.OptimisticLockException.class})
    ProblemDetail changedMeanwhile(RuntimeException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, Versions.CHANGED);
    }
}
