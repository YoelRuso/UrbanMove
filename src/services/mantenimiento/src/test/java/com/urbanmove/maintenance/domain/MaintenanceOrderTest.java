package com.urbanmove.maintenance.domain;

import com.urbanmove.maintenance.domain.MaintenanceRuleException.Rule;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MaintenanceOrderTest {

    private static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");
    private static final UserId ANA = new UserId(UUID.randomUUID());
    private static final UserId LUIS = new UserId(UUID.randomUUID());
    private static final UUID ZONE = UUID.randomUUID();

    private final MaintenanceOrder open =
            MaintenanceOrder.open(UUID.randomUUID(), MaintenanceType.REPAIR, MaintenanceReason.BREAKDOWN,
                    Optional.empty(), NOW);

    private static MaintenanceOrder finishRunning(MaintenanceOrder order, Instant at) {
        return order.finishTask(order.tasks().getLast().id(), Optional.of("done"), at);
    }

    private static void assertBreaks(Rule rule, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(MaintenanceRuleException.class,
                e -> assertThat(e.rule()).isEqualTo(rule));
    }

    @Test
    void goesFromOpenToCompleted() {
        MaintenanceOrder withdrawn = open.withdraw(ANA, NOW.plusSeconds(10));
        assertThat(withdrawn.status()).isEqualTo(MaintenanceStatus.IN_PROGRESS);
        assertThat(withdrawn.assignee()).contains(ANA);
        assertThat(withdrawn.withdrawnEvent().payload()).containsEntry("reason", MaintenanceReason.BREAKDOWN);

        MaintenanceOrder repairing = withdrawn.startTask(MaintenanceType.REPAIR, ANA, NOW.plusSeconds(20));
        assertThat(repairing.lastTaskEvent().type()).isEqualTo("MaintenanceTaskStarted");

        MaintenanceOrder repaired = finishRunning(repairing, NOW.plusSeconds(30));
        assertThat(repaired.lastTaskEvent().type()).isEqualTo("MaintenanceTaskFinished");
        assertThat(repaired.tasks().getFirst().notes()).contains("done");

        MaintenanceOrder returned = repaired.returnToService(ZONE, NOW.plusSeconds(40));
        assertThat(returned.status()).isEqualTo(MaintenanceStatus.COMPLETED);
        assertThat(returned.closedAt()).contains(NOW.plusSeconds(40));
        assertThat(returned.returnedEvent().payload()).containsEntry("zoneId", ZONE);
    }

    @Test
    void withdrawingKeepsThePreviousAssignee() {
        assertThat(open.assign(LUIS).withdraw(ANA, NOW).assignee()).contains(LUIS);
    }

    @Test
    void onlyOneTaskRunsAtATime() {
        MaintenanceOrder working = open.withdraw(ANA, NOW).startTask(MaintenanceType.RECHARGE, ANA, NOW);

        assertBreaks(Rule.TASK_IN_PROGRESS, () -> working.startTask(MaintenanceType.REPAIR, ANA, NOW));
        assertBreaks(Rule.TASK_IN_PROGRESS, () -> working.returnToService(ZONE, NOW));
        assertThat(finishRunning(working, NOW).startTask(MaintenanceType.REPAIR, ANA, NOW).tasks()).hasSize(2);
    }

    @Test
    void aVehicleIsNotReturnedWithoutAnyWork() {
        assertBreaks(Rule.NO_FINISHED_TASK, () -> open.withdraw(ANA, NOW).returnToService(ZONE, NOW));
    }

    @Test
    void rejectsOperationsOutOfOrder() {
        MaintenanceOrder withdrawn = open.withdraw(ANA, NOW);
        MaintenanceOrder cancelled = open.cancel(NOW);

        assertBreaks(Rule.INVALID_STATE, () -> open.startTask(MaintenanceType.REPAIR, ANA, NOW));
        assertBreaks(Rule.INVALID_STATE, () -> open.returnToService(ZONE, NOW));
        assertBreaks(Rule.INVALID_STATE, () -> withdrawn.withdraw(ANA, NOW));
        assertBreaks(Rule.INVALID_STATE, () -> withdrawn.cancel(NOW));
        assertBreaks(Rule.INVALID_STATE, () -> cancelled.withdraw(ANA, NOW));
        assertBreaks(Rule.INVALID_STATE, () -> cancelled.assign(ANA));
    }

    @Test
    void finishesOnlyItsOwnRunningTasks() {
        MaintenanceOrder done = finishRunning(open.withdraw(ANA, NOW).startTask(MaintenanceType.REPAIR, ANA, NOW), NOW);

        assertBreaks(Rule.TASK_NOT_FOUND, () -> done.finishTask(UUID.randomUUID(), Optional.empty(), NOW));
        assertBreaks(Rule.INVALID_STATE,
                () -> done.finishTask(done.tasks().getFirst().id(), Optional.empty(), NOW));
    }
}
