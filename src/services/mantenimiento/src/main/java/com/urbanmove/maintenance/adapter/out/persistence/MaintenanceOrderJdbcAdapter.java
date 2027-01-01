package com.urbanmove.maintenance.adapter.out.persistence;

import com.urbanmove.maintenance.application.port.in.PageQuery;
import com.urbanmove.maintenance.application.port.in.PageResult;
import com.urbanmove.maintenance.application.port.out.MaintenanceOrderRepository;
import com.urbanmove.maintenance.domain.MaintenanceOrder;
import com.urbanmove.maintenance.domain.MaintenanceReason;
import com.urbanmove.maintenance.domain.MaintenanceStatus;
import com.urbanmove.maintenance.domain.MaintenanceTask;
import com.urbanmove.maintenance.domain.MaintenanceType;
import com.urbanmove.maintenance.domain.UserId;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/** Adaptador de salida JDBC: tablas {@code maintenance_order} y {@code maintenance_task}. */
@Component
class MaintenanceOrderJdbcAdapter implements MaintenanceOrderRepository {

    private static final String SELECT = """
            SELECT id, resource_id, type, reason, incident_id, status, assignee_id, return_zone_id, created_at,
                   withdrawn_at, closed_at, version
              FROM maintenance_order
            """;
    // Los filtros opcionales se resuelven en SQL con "parámetro nulo = sin filtro".
    private static final String FILTER = """
             WHERE (CAST(:status AS VARCHAR) IS NULL OR status = :status)
               AND (CAST(:resource AS UUID) IS NULL OR resource_id = :resource)
            """;

    private final JdbcClient jdbc;

    MaintenanceOrderJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean insertIfNoneActive(MaintenanceOrder order) {
        // ON CONFLICT DO NOTHING: si el recurso ya tiene una orden activa, devuelve 0 filas sin abortar la
        // transacción, y la aplicación decide qué hacer.
        return jdbc.sql("""
                        INSERT INTO maintenance_order (id, resource_id, type, reason, incident_id, status, created_at,
                                                       version)
                        VALUES (:id, :resource, :type, :reason, :incident, :status, :createdAt, :version)
                        ON CONFLICT DO NOTHING
                        """)
                .param("id", order.id())
                .param("resource", order.resourceId())
                .param("type", order.type().name())
                .param("reason", order.reason().name())
                .param("incident", order.incidentId().orElse(null))
                .param("status", order.status().name())
                .param("createdAt", Timestamp.from(order.createdAt()))
                .param("version", order.version())
                .update() == 1;
    }

    @Override
    public Optional<MaintenanceOrder> findById(UUID id) {
        return jdbc.sql(SELECT + " WHERE id = :id").param("id", id).query((rs, row) -> OrderRow.of(rs)).optional()
                .map(row -> row.toDomain(tasksOf(List.of(id)).getOrDefault(id, List.of())));
    }

    @Override
    public PageResult<MaintenanceOrder> find(Optional<MaintenanceStatus> status, Optional<UUID> resourceId,
                                             PageQuery page) {
        String statusName = status.map(Enum::name).orElse(null);
        UUID resource = resourceId.orElse(null);
        List<OrderRow> rows = jdbc.sql(SELECT + FILTER + " ORDER BY created_at DESC, id LIMIT :limit OFFSET :offset")
                .param("status", statusName)
                .param("resource", resource)
                .param("limit", page.size())
                .param("offset", (long) page.page() * page.size())
                .query((rs, row) -> OrderRow.of(rs))
                .list();
        long total = jdbc.sql("SELECT COUNT(*) FROM maintenance_order" + FILTER)
                .param("status", statusName)
                .param("resource", resource)
                .query(Long.class)
                .single();
        // Las tareas de toda la página en una sola consulta, no una por orden.
        Map<UUID, List<MaintenanceTask>> tasks = tasksOf(rows.stream().map(OrderRow::id).toList());
        List<MaintenanceOrder> items = rows.stream()
                .map(row -> row.toDomain(tasks.getOrDefault(row.id(), List.of()))).toList();
        return new PageResult<>(items, page.page(), page.size(), total);
    }

    @Override
    public boolean update(MaintenanceOrder order) {
        boolean updated = jdbc.sql("""
                        UPDATE maintenance_order
                           SET status = :status, assignee_id = :assignee, return_zone_id = :returnZone,
                               withdrawn_at = :withdrawnAt, closed_at = :closedAt, version = version + 1
                         WHERE id = :id AND version = :version
                        """)
                .param("id", order.id())
                .param("version", order.version())
                .param("status", order.status().name())
                .param("assignee", order.assignee().map(UserId::value).orElse(null))
                .param("returnZone", order.returnZoneId().orElse(null))
                .param("withdrawnAt", timestamp(order.withdrawnAt()))
                .param("closedAt", timestamp(order.closedAt()))
                .update() == 1;
        if (updated) {
            order.tasks().forEach(task -> saveTask(order.id(), task));
        }
        return updated;
    }

    private void saveTask(UUID orderId, MaintenanceTask task) {
        jdbc.sql("""
                        INSERT INTO maintenance_task (id, order_id, type, performed_by, started_at, finished_at, notes)
                        VALUES (:id, :order, :type, :performedBy, :startedAt, :finishedAt, :notes)
                        ON CONFLICT (id) DO UPDATE SET finished_at = EXCLUDED.finished_at, notes = EXCLUDED.notes
                        """)
                .param("id", task.id())
                .param("order", orderId)
                .param("type", task.type().name())
                .param("performedBy", task.performedBy().value())
                .param("startedAt", Timestamp.from(task.startedAt()))
                .param("finishedAt", timestamp(task.finishedAt()))
                .param("notes", task.notes().orElse(null))
                .update();
    }

    private Map<UUID, List<MaintenanceTask>> tasksOf(List<UUID> orderIds) {
        record TaskRow(UUID orderId, MaintenanceTask task) {
        }
        return jdbc.sql("""
                        SELECT order_id, id, type, performed_by, started_at, finished_at, notes
                          FROM maintenance_task
                         WHERE order_id = ANY (CAST(:orders AS UUID[]))
                         ORDER BY started_at, id
                        """)
                .param("orders", orderIds.toArray(UUID[]::new))
                .query((rs, row) -> new TaskRow(rs.getObject("order_id", UUID.class), new MaintenanceTask(
                        rs.getObject("id", UUID.class),
                        MaintenanceType.valueOf(rs.getString("type")),
                        new UserId(rs.getObject("performed_by", UUID.class)),
                        rs.getTimestamp("started_at").toInstant(),
                        instant(rs, "finished_at"),
                        Optional.ofNullable(rs.getString("notes")))))
                .list().stream()
                .collect(Collectors.groupingBy(TaskRow::orderId,
                        Collectors.mapping(TaskRow::task, Collectors.toList())));
    }

    private static Timestamp timestamp(Optional<Instant> value) {
        return value.map(Timestamp::from).orElse(null);
    }

    private static Optional<Instant> instant(ResultSet rs, String column) throws SQLException {
        return Optional.ofNullable(rs.getTimestamp(column)).map(Timestamp::toInstant);
    }

    /** Fila de la orden, a la que le faltan las tareas. */
    private record OrderRow(UUID id, UUID resourceId, MaintenanceType type, MaintenanceReason reason,
                            Optional<UUID> incidentId, MaintenanceStatus status, Optional<UserId> assignee,
                            Optional<UUID> returnZoneId, Instant createdAt, Optional<Instant> withdrawnAt,
                            Optional<Instant> closedAt, int version) {

        static OrderRow of(ResultSet rs) throws SQLException {
            return new OrderRow(
                    rs.getObject("id", UUID.class),
                    rs.getObject("resource_id", UUID.class),
                    MaintenanceType.valueOf(rs.getString("type")),
                    MaintenanceReason.valueOf(rs.getString("reason")),
                    Optional.ofNullable(rs.getObject("incident_id", UUID.class)),
                    MaintenanceStatus.valueOf(rs.getString("status")),
                    Optional.ofNullable(rs.getObject("assignee_id", UUID.class)).map(UserId::new),
                    Optional.ofNullable(rs.getObject("return_zone_id", UUID.class)),
                    rs.getTimestamp("created_at").toInstant(),
                    instant(rs, "withdrawn_at"),
                    instant(rs, "closed_at"),
                    rs.getInt("version"));
        }

        MaintenanceOrder toDomain(List<MaintenanceTask> tasks) {
            return new MaintenanceOrder(id, resourceId, type, reason, incidentId, status, assignee, returnZoneId,
                    createdAt, withdrawnAt, closedAt, tasks, version);
        }
    }
}
