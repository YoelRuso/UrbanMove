package com.urbanmove.maintenance.adapter.in.rest;

import com.urbanmove.maintenance.application.AvailabilityUnreachableException;
import com.urbanmove.maintenance.application.ConflictException;
import com.urbanmove.maintenance.application.ForbiddenException;
import com.urbanmove.maintenance.application.InvalidRequestException;
import com.urbanmove.maintenance.application.NotFoundException;
import com.urbanmove.maintenance.config.CorrelationId;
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
 * {@code correlationId} (docs/06-estandares/api.md). Los errores propios de Spring reciben como {@code code} el
 * nombre del estado HTTP, por ejemplo {@code BAD_REQUEST}.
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
    ProblemDetail handle(AvailabilityUnreachableException e) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "AVAILABILITY_UNREACHABLE", e);
    }

    @ExceptionHandler
    ProblemDetail handle(ForbiddenException e) {
        return problem(HttpStatus.FORBIDDEN, e.code(), e);
    }

    @ExceptionHandler
    ProblemDetail handle(NotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, e.code(), e);
    }

    @ExceptionHandler
    ProblemDetail handle(ConflictException e) {
        return problem(HttpStatus.CONFLICT, e.code(), e);
    }

    @ExceptionHandler
    ProblemDetail handle(InvalidRequestException e) {
        return problem(HttpStatus.BAD_REQUEST, e.code(), e);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        // Algunas excepciones de Spring llegan sin cuerpo: el ProblemDetail va dentro de la excepción.
        Object problemBody = body == null && ex instanceof ErrorResponse response ? response.getBody() : body;
        if (problemBody instanceof ProblemDetail problem) {
            HttpStatus status = HttpStatus.resolve(statusCode.value());
            enrich(problem, status == null ? "HTTP_" + statusCode.value() : status.name());
        }
        return super.handleExceptionInternal(ex, problemBody, headers, statusCode, request);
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
