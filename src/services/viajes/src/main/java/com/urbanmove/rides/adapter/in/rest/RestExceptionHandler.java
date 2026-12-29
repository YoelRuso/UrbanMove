package com.urbanmove.rides.adapter.in.rest;

import com.urbanmove.rides.application.DependencyUnreachableException;
import com.urbanmove.rides.application.IdempotencyKeyConflictException;
import com.urbanmove.rides.application.ReservationNotActiveException;
import com.urbanmove.rides.application.ReservationNotFoundException;
import com.urbanmove.rides.application.ReservationResourceMismatchException;
import com.urbanmove.rides.application.ResourceNotFoundException;
import com.urbanmove.rides.application.ResourceUnavailableException;
import com.urbanmove.rides.application.RideAccessDeniedException;
import com.urbanmove.rides.application.RideConflictException;
import com.urbanmove.rides.application.RideNotFoundException;
import com.urbanmove.rides.application.ZoneNotAllowedException;
import com.urbanmove.rides.config.CorrelationId;
import com.urbanmove.rides.domain.InvalidTransitionException;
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
 * {@code correlationId}, como acordó el grupo (docs/06-estandares/api.md). Los errores propios de Spring
 * (400 de validación, cabecera que falta...) pasan por {@link #handleExceptionInternal} y reciben como
 * {@code code} el nombre del estado HTTP, por ejemplo {@code BAD_REQUEST}.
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
    ProblemDetail handle(RideAccessDeniedException e) {
        return problem(HttpStatus.FORBIDDEN, "FORBIDDEN", e);
    }

    @ExceptionHandler
    ProblemDetail handle(RideNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "RIDE_NOT_FOUND", e);
    }

    @ExceptionHandler
    ProblemDetail handle(ReservationNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "RESERVATION_NOT_FOUND", e);
    }

    @ExceptionHandler
    ProblemDetail handle(ResourceNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", e);
    }

    @ExceptionHandler
    ProblemDetail handle(ReservationNotActiveException e) {
        return problem(HttpStatus.CONFLICT, "RESERVATION_NOT_ACTIVE", e);
    }

    @ExceptionHandler
    ProblemDetail handle(ResourceUnavailableException e) {
        return problem(HttpStatus.CONFLICT, "RESOURCE_UNAVAILABLE", e);
    }

    @ExceptionHandler
    ProblemDetail handle(ReservationResourceMismatchException e) {
        return problem(HttpStatus.BAD_REQUEST, "RESERVATION_RESOURCE_MISMATCH", e);
    }

    @ExceptionHandler
    ProblemDetail handle(ZoneNotAllowedException e) {
        return problem(HttpStatus.BAD_REQUEST, "ZONE_NOT_ALLOWED", e);
    }

    @ExceptionHandler({InvalidTransitionException.class, RideConflictException.class})
    ProblemDetail handleInvalidState(RuntimeException e) {
        return problem(HttpStatus.CONFLICT, "INVALID_STATE", e);
    }

    @ExceptionHandler
    ProblemDetail handle(DependencyUnreachableException e) {
        LOG.warn("{}: {}", e.code(), e.getMessage());
        return problem(HttpStatus.SERVICE_UNAVAILABLE, e.code(), e);
    }

    @ExceptionHandler
    ProblemDetail handle(IdempotencyKeyConflictException e) {
        return problem(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_CONFLICT", e);
    }

    @ExceptionHandler
    ProblemDetail handle(InvalidIdempotencyKeyException e) {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY", e);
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
