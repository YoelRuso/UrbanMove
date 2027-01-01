package com.urbanmove.maintenance.domain;

import java.util.Objects;

/** La operación no se puede hacer en el estado actual de la orden. */
public class MaintenanceRuleException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** Regla incumplida. Su nombre es también el {@code code} del error de la API. */
    public enum Rule {
        INVALID_STATE,
        TASK_IN_PROGRESS,
        NO_FINISHED_TASK,
        TASK_NOT_FOUND
    }

    private final Rule rule;

    public MaintenanceRuleException(Rule rule, String message) {
        super(message);
        this.rule = Objects.requireNonNull(rule, "rule");
    }

    public Rule rule() {
        return rule;
    }
}
