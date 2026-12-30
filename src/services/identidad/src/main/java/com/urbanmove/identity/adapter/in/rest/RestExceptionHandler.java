package com.urbanmove.identity.adapter.in.rest;

import com.urbanmove.identity.domain.EmailAlreadyRegisteredException;
import com.urbanmove.identity.domain.InvalidCredentialsException;
import com.urbanmove.identity.domain.InvalidEmailException;
import com.urbanmove.identity.domain.RoleNotAssignableException;
import com.urbanmove.identity.domain.UserNotFoundException;
import com.urbanmove.identity.domain.WeakPasswordException;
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
 * Traduce los errores de negocio a {@code application/problem+json} (RFC 9457), con los campos acordados en
 * docs/06-estandares/api.md. Los errores propios de Spring reciben como {@code code} el nombre del estado HTTP.
 */
@RestControllerAdvice
class RestExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler
    ProblemDetail handle(EmailAlreadyRegisteredException e) {
        return Problems.of(HttpStatus.CONFLICT, "EMAIL_ALREADY_REGISTERED", e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handle(InvalidCredentialsException e) {
        return Problems.of(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handle(UserNotFoundException e) {
        return Problems.of(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handle(InvalidEmailException e) {
        return Problems.of(HttpStatus.BAD_REQUEST, "INVALID_EMAIL", e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handle(WeakPasswordException e) {
        return Problems.of(HttpStatus.BAD_REQUEST, "WEAK_PASSWORD", e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handle(RoleNotAssignableException e) {
        return Problems.of(HttpStatus.BAD_REQUEST, "ROLE_NOT_ASSIGNABLE", e.getMessage());
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        // Algunas excepciones de Spring llegan sin cuerpo: el ProblemDetail va dentro de la excepción.
        Object problemBody = body == null && ex instanceof ErrorResponse response ? response.getBody() : body;
        if (problemBody instanceof ProblemDetail problem) {
            HttpStatus status = HttpStatus.resolve(statusCode.value());
            Problems.enrich(problem, status == null ? "HTTP_" + statusCode.value() : status.name());
        }
        return super.handleExceptionInternal(ex, problemBody, headers, statusCode, request);
    }
}
