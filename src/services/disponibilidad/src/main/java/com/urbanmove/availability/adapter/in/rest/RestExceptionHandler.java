package com.urbanmove.availability.adapter.in.rest;

import com.urbanmove.availability.application.AccessDeniedException;
import com.urbanmove.availability.application.ResourceNotFoundException;
import com.urbanmove.availability.config.CorrelationId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Traduce las excepciones a {@code application/problem+json} (RFC 9457) con los campos extra {@code code} y
 * {@code correlationId} (docs/06-estandares/api.md). Los errores propios de Spring (400 de validación,
 * parámetro con formato incorrecto...) reciben como {@code code} el nombre del estado HTTP.
 */
@RestControllerAdvice
class RestExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(RestExceptionHandler.class);

    @ExceptionHandler
    ProblemDetail handle(UnauthenticatedException e) {
        return problem(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", e);
    }

    @ExceptionHandler
    ProblemDetail handle(IdentityUnreachableException e) {
        LOG.warn("IDENTITY_UNREACHABLE: {}", e.getCause().getMessage());
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "IDENTITY_UNREACHABLE", e);
    }

    @ExceptionHandler
    ProblemDetail handle(AccessDeniedException e) {
        return problem(HttpStatus.FORBIDDEN, "FORBIDDEN", e);
    }

    @ExceptionHandler
    ProblemDetail handle(ResourceNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", e);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        // Algunas excepciones de Spring llegan sin cuerpo: el ProblemDetail va dentro de la excepción.
        if (body == null && ex instanceof ErrorResponse errorResponse) {
            body = errorResponse.getBody();
        }
        if (body instanceof ProblemDetail problem) {
            HttpStatus status = HttpStatus.resolve(statusCode.value());
            enrich(problem, status == null ? "HTTP_" + statusCode.value() : status.name());
        }
        return super.handleExceptionInternal(ex, body, headers, statusCode, request);
    }

    private static ProblemDetail problem(HttpStatus status, String code, RuntimeException e) {
        return enrich(ProblemDetail.forStatusAndDetail(status, e.getMessage()), code);
    }

    private static ProblemDetail enrich(ProblemDetail problem, String code) {
        if (problem.getProperties() == null || !problem.getProperties().containsKey("code")) {
            problem.setProperty("code", code);
        }
        CorrelationId.current().ifPresent(id -> problem.setProperty("correlationId", id.toString()));
        return problem;
    }
}
