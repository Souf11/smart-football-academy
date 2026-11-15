package com.smartfootball.common.api;

import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(NotFoundException.class)
    ProblemDetail notFound(NotFoundException e) { return problem(HttpStatus.NOT_FOUND, e.getMessage()); }

    @ExceptionHandler({ConflictException.class, OptimisticLockingFailureException.class})
    ProblemDetail conflict(RuntimeException e) {
        return problem(HttpStatus.CONFLICT, e instanceof ConflictException ? e.getMessage() : "The record changed. Reload and retry with its current version.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail integrity() { return problem(HttpStatus.CONFLICT, "This operation conflicts with an existing record or reference."); }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException e) {
        var detail = problem(HttpStatus.BAD_REQUEST, "One or more fields are invalid.");
        detail.setProperty("errors", e.getBindingResult().getFieldErrors().stream()
                .map(f -> new FieldError(f.getField(), f.getDefaultMessage())).toList());
        return detail;
    }

    @ExceptionHandler({IllegalArgumentException.class, ConstraintViolationException.class, java.time.DateTimeException.class})
    ProblemDetail badRequest(RuntimeException e) { return problem(HttpStatus.BAD_REQUEST, e.getMessage()); }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class, com.fasterxml.jackson.core.JsonProcessingException.class})
    ProblemDetail malformed() { return problem(HttpStatus.BAD_REQUEST, "Malformed JSON, date, identifier or query parameter."); }

    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail forbidden() { return problem(HttpStatus.FORBIDDEN, "You do not have access to this resource."); }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail tooLarge() { return problem(HttpStatus.PAYLOAD_TOO_LARGE, "The upload exceeds the configured size limit."); }

    private ProblemDetail problem(HttpStatus status, String message) { return ProblemDetail.forStatusAndDetail(status, message); }
    private record FieldError(String field, String message) {}
}
