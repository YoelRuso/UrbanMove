package com.urbanmove.acquisitions.adapter.out.persistence;

import com.urbanmove.acquisitions.application.port.in.PageQuery;
import com.urbanmove.acquisitions.application.port.in.PageResult;
import com.urbanmove.acquisitions.application.port.out.AcquisitionRepository;
import com.urbanmove.acquisitions.domain.Acquisition;
import com.urbanmove.acquisitions.domain.ResourceType;
import com.urbanmove.acquisitions.domain.UserId;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Adaptador de salida JDBC: tablas {@code acquisition} y {@code acquired_resource}. */
@Component
class AcquisitionJdbcAdapter implements AcquisitionRepository {

    // Los recursos se leen en la misma consulta, en el orden en que se crearon.
    private static final String SELECT = """
            SELECT id, resource_type, model, initial_zone_id, purchased_at, registered_by, registered_at,
                   ARRAY(SELECT resource_id FROM acquired_resource
                          WHERE acquisition_id = acquisition.id ORDER BY position) AS resource_ids
              FROM acquisition
            """;

    private final JdbcClient jdbc;

    AcquisitionJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(Acquisition acquisition) {
        jdbc.sql("""
                        INSERT INTO acquisition (id, resource_type, model, initial_zone_id, purchased_at,
                                                 registered_by, registered_at)
                        VALUES (:id, :type, :model, :zone, :purchasedAt, :registeredBy, :registeredAt)
                        """)
                .param("id", acquisition.id())
                .param("type", acquisition.resourceType().name())
                .param("model", acquisition.model())
                .param("zone", acquisition.initialZoneId())
                .param("purchasedAt", Timestamp.from(acquisition.purchasedAt()))
                .param("registeredBy", acquisition.registeredBy().value())
                .param("registeredAt", Timestamp.from(acquisition.registeredAt()))
                .update();
        // Una sola sentencia para todos los recursos: unnest numera el array según su orden.
        jdbc.sql("""
                        INSERT INTO acquired_resource (resource_id, acquisition_id, position)
                        SELECT resource_id, :acquisition, position
                          FROM unnest(CAST(:resources AS UUID[])) WITH ORDINALITY AS r (resource_id, position)
                        """)
                .param("acquisition", acquisition.id())
                .param("resources", acquisition.resourceIds().toArray(UUID[]::new))
                .update();
    }

    @Override
    public Optional<Acquisition> findById(UUID id) {
        return jdbc.sql(SELECT + " WHERE id = :id").param("id", id).query((rs, row) -> toDomain(rs)).optional();
    }

    @Override
    public PageResult<Acquisition> find(PageQuery page) {
        List<Acquisition> items = jdbc.sql(SELECT + " ORDER BY registered_at DESC, id LIMIT :limit OFFSET :offset")
                .param("limit", page.size())
                .param("offset", (long) page.page() * page.size())
                .query((rs, row) -> toDomain(rs))
                .list();
        long total = jdbc.sql("SELECT COUNT(*) FROM acquisition").query(Long.class).single();
        return new PageResult<>(items, page.page(), page.size(), total);
    }

    private static Acquisition toDomain(ResultSet rs) throws SQLException {
        return new Acquisition(
                rs.getObject("id", UUID.class),
                ResourceType.valueOf(rs.getString("resource_type")),
                rs.getString("model"),
                rs.getObject("initial_zone_id", UUID.class),
                rs.getTimestamp("purchased_at").toInstant(),
                new UserId(rs.getObject("registered_by", UUID.class)),
                rs.getTimestamp("registered_at").toInstant(),
                List.of((UUID[]) rs.getArray("resource_ids").getArray()));
    }
}
