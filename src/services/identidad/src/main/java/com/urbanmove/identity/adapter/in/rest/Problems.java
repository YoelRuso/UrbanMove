package com.urbanmove.identity.adapter.in.rest;

import com.urbanmove.identity.config.CorrelationId;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

/** Errores {@code application/problem+json} con los campos extra {@code code} y {@code correlationId}. */
final class Problems {

    private Problems() {
    }

    static ProblemDetail of(HttpStatus status, String code, String detail) {
        return enrich(ProblemDetail.forStatusAndDetail(status, detail), code);
    }

    static ProblemDetail enrich(ProblemDetail problem, String code) {
        if (problem.getProperties() == null || !problem.getProperties().containsKey("code")) {
            problem.setProperty("code", code);
        }
        CorrelationId.current().ifPresent(id -> problem.setProperty("correlationId", id.toString()));
        return problem;
    }
}
