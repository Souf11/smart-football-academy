package com.smartfootball.common.api;

import jakarta.validation.ConstraintViolationException;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import java.net.URI;

@RestControllerAdvice
public class ApiExceptionHandler implements ResponseBodyAdvice<ProblemDetail> {
    private static final URI UNTYPED = URI.create("about:blank");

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

    @ExceptionHandler(PropertyReferenceException.class)
    ProblemDetail unknownSort() { return problem(HttpStatus.BAD_REQUEST, "Unknown sort property."); }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class, tools.jackson.core.JacksonException.class})
    ProblemDetail malformed() { return problem(HttpStatus.BAD_REQUEST, "Malformed JSON, date, identifier or query parameter."); }

    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail forbidden() { return problem(HttpStatus.FORBIDDEN, "You do not have access to this resource."); }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail tooLarge() { return problem(HttpStatus.CONTENT_TOO_LARGE, "The upload exceeds the configured size limit."); }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return ProblemDetail.class.isAssignableFrom(returnType.getParameterType());
    }

    /** Spring 7 no longer fills these two fields in; API clients have always received them. */
    @Override
    public ProblemDetail beforeBodyWrite(ProblemDetail body, MethodParameter returnType, MediaType contentType,
            Class<? extends HttpMessageConverter<?>> converterType, ServerHttpRequest request, ServerHttpResponse response) {
        if (body == null) return null;
        if (body.getType() == null) body.setType(UNTYPED);
        if (body.getInstance() == null) body.setInstance(URI.create(request.getURI().getRawPath()));
        return body;
    }

    private ProblemDetail problem(HttpStatus status, String message) { return ProblemDetail.forStatusAndDetail(status, message); }
    private record FieldError(String field, String message) {}
}
