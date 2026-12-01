package com.urbanmove.reservations.adapter.in.rest;

import com.urbanmove.reservations.application.AvailabilityUnreachableException;
import com.urbanmove.reservations.application.ReservationAccessDeniedException;
import com.urbanmove.reservations.application.ReservationConflictException;
import com.urbanmove.reservations.application.ReservationNotFoundException;
import com.urbanmove.reservations.application.ResourceUnavailableException;
import com.urbanmove.reservations.domain.InvalidTransitionException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Traduce las excepciones a respuestas {@code application/problem+json} (RFC 9457) con un campo
 * {@code code} estable para el cliente. PROVISIONAL: el formato de error común lo decide el grupo
 * (decisión 8 de la propuesta de contratos). Los errores de validación de Spring (400) también salen
 * como problem+json gracias a {@link ResponseEntityExceptionHandler}.
 */
@RestControllerAdvice
class RestExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler
    ProblemDetail handle(UnauthenticatedException e) {
        return problem(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", e);
    }

    @ExceptionHandler
    ProblemDetail handle(ReservationAccessDeniedException e) {
        return problem(HttpStatus.FORBIDDEN, "FORBIDDEN", e);
    }

    @ExceptionHandler
    ProblemDetail handle(ReservationNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "RESERVATION_NOT_FOUND", e);
    }

    @ExceptionHandler
    ProblemDetail handle(ResourceUnavailableException e) {
        return problem(HttpStatus.CONFLICT, "RESOURCE_UNAVAILABLE", e);
    }

    @ExceptionHandler({InvalidTransitionException.class, ReservationConflictException.class})
    ProblemDetail handleInvalidState(RuntimeException e) {
        return problem(HttpStatus.CONFLICT, "INVALID_STATE", e);
    }

    @ExceptionHandler
    ProblemDetail handle(AvailabilityUnreachableException e) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "AVAILABILITY_UNREACHABLE", e);
    }

    private static ProblemDetail problem(HttpStatus status, String code, RuntimeException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, e.getMessage());
        problem.setProperty("code", code);
        return problem;
    }
}
