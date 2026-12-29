package com.urbanmove.relocation.adapter.out.persistence;

import com.urbanmove.relocation.application.port.in.PageQuery;
import com.urbanmove.relocation.application.port.in.PageResult;
import com.urbanmove.relocation.application.port.out.RelocationOrderRepository;
import com.urbanmove.relocation.domain.RelocationOrder;
import com.urbanmove.relocation.domain.RelocationOrigin;
import com.urbanmove.relocation.domain.RelocationStatus;
import com.urbanmove.relocation.domain.ResourceType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
class RelocationOrderJdbcAdapter implements RelocationOrderRepository {

    private static final String SELECT = """
            SELECT id, from_zone_id, to_zone_id, resource_type, quantity, status, origin, assignee_id,
                   created_at, started_at, closed_at,
                   ARRAY(SELECT resource_id FROM relocated_resource
                          WHERE order_id = relocation_order.id ORDER BY position) AS moved_resource_ids
              FROM relocation_order
            """;
    private static final String FILTER = """
            WHERE (CAST(:status AS VARCHAR) IS NULL OR status = :status)
              AND (CAST(:zone AS UUID) IS NULL OR to_zone_id = :zone)
            """;

    private final JdbcClient jdbc;

    RelocationOrderJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean insertIfFree(RelocationOrder order) {
        // Un aviso sin hueco debe poder confirmar su marca de procesado.
        return jdbc.sql("""
                        INSERT INTO relocation_order (id, from_zone_id, to_zone_id, resource_type, quantity,
                                                      status, origin, created_at)
                        VALUES (:id, :fromZone, :toZone, :type, :quantity, :status, :origin, :createdAt)
                        ON CONFLICT DO NOTHING
                        """)
                .param("id", order.id())
                .param("fromZone", order.fromZoneId())
                .param("toZone", order.toZoneId())
                .param("type", order.resourceType().name())
                .param("quantity", order.quantity())
                .param("status", order.status().name())
                .param("origin", order.origin().name())
                .param("createdAt", Timestamp.from(order.createdAt()))
                .update() == 1;
    }

    @Override
    public boolean updateIfStatus(RelocationOrder order, RelocationStatus expected) {
        // Al empezar o cancelar, una reasignación concurrente tampoco debe perderse.
        int updated = jdbc.sql("""
                        UPDATE relocation_order
                           SET status = :status, assignee_id = :assignee, started_at = :startedAt, closed_at = :closedAt
                         WHERE id = :id AND status = :expected
                           AND (:status = 'ASSIGNED' OR assignee_id IS NOT DISTINCT FROM :assignee)
                        """)
                .param("id", order.id())
                .param("expected", expected.name())
                .param("status", order.status().name())
                .param("assignee", order.assigneeId())
                .param("startedAt", timestamp(order.startedAt()))
                .param("closedAt", timestamp(order.closedAt()))
                .update();
        if (updated == 1 && order.status() == RelocationStatus.COMPLETED) {
            jdbc.sql("""
                            INSERT INTO relocated_resource (order_id, resource_id, position)
                            SELECT :orderId, resource_id, position
                              FROM unnest(CAST(:resources AS UUID[])) WITH ORDINALITY AS r (resource_id, position)
                            """)
                    .param("orderId", order.id())
                    .param("resources", order.movedResourceIds().toArray(UUID[]::new))
                    .update();
        }
        return updated == 1;
    }

    @Override
    public Optional<RelocationOrder> findById(UUID id) {
        return jdbc.sql(SELECT + " WHERE id = :id").param("id", id).query((rs, row) -> toDomain(rs)).optional();
    }

    @Override
    public PageResult<RelocationOrder> find(Optional<RelocationStatus> status, Optional<UUID> toZoneId, PageQuery page) {
        String statusName = status.map(Enum::name).orElse(null);
        UUID zone = toZoneId.orElse(null);
        List<RelocationOrder> items = jdbc.sql(SELECT + FILTER + " ORDER BY created_at DESC, id LIMIT :limit OFFSET :offset")
                .param("status", statusName)
                .param("zone", zone)
                .param("limit", page.size())
                .param("offset", (long) page.page() * page.size())
                .query((rs, row) -> toDomain(rs))
                .list();
        long total = jdbc.sql("SELECT COUNT(*) FROM relocation_order " + FILTER)
                .param("status", statusName)
                .param("zone", zone)
                .query(Long.class).single();
        return new PageResult<>(items, page.page(), page.size(), total);
    }

    private static RelocationOrder toDomain(ResultSet rs) throws SQLException {
        return new RelocationOrder(
                rs.getObject("id", UUID.class),
                rs.getObject("from_zone_id", UUID.class),
                rs.getObject("to_zone_id", UUID.class),
                ResourceType.valueOf(rs.getString("resource_type")),
                rs.getInt("quantity"),
                RelocationStatus.valueOf(rs.getString("status")),
                RelocationOrigin.valueOf(rs.getString("origin")),
                rs.getObject("assignee_id", UUID.class),
                List.of((UUID[]) rs.getArray("moved_resource_ids").getArray()),
                rs.getTimestamp("created_at").toInstant(),
                instant(rs.getTimestamp("started_at")),
                instant(rs.getTimestamp("closed_at")));
    }

    private static Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }

    private static Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }
}
