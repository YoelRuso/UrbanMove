package com.urbanmove.availability.adapter.out.persistence;

import com.urbanmove.availability.application.port.in.PageQuery;
import com.urbanmove.availability.application.port.in.PageResult;
import com.urbanmove.availability.application.port.in.ReservableFilter;
import com.urbanmove.availability.application.port.out.ResourceRepository;
import com.urbanmove.availability.domain.Resource;
import com.urbanmove.availability.domain.ResourceId;
import com.urbanmove.availability.domain.ResourceState;
import com.urbanmove.availability.domain.ResourceType;
import com.urbanmove.availability.domain.ZoneId;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Adaptador de salida JDBC: tabla {@code resource}, con actualizaciones condicionadas a la versión. */
@Component
class ResourceJdbcAdapter implements ResourceRepository {

    private static final String COLUMNS = "id, type, zone_id, state, version, updated_at, low_battery_at";
    // Los filtros opcionales se resuelven en SQL con "parámetro nulo = sin filtro".
    private static final String RESERVABLE_WHERE = """
            WHERE state = :state
              AND (CAST(:zone AS UUID) IS NULL OR zone_id = :zone)
              AND (CAST(:type AS VARCHAR) IS NULL OR type = :type)
            """;

    private final JdbcClient jdbc;

    ResourceJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Resource> findById(ResourceId id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM resource WHERE id = :id")
                .param("id", id.value())
                .query((rs, row) -> toDomain(rs))
                .optional();
    }

    @Override
    public boolean insert(Resource r) {
        return jdbc.sql("""
                        INSERT INTO resource (id, type, zone_id, state, version, updated_at)
                        VALUES (:id, :type, :zone, :state, 0, :updatedAt)
                        ON CONFLICT (id) DO NOTHING
                        """)
                .param("id", r.id().value())
                .param("type", r.type().name())
                .param("zone", r.zone().value())
                .param("state", r.state().name())
                .param("updatedAt", Timestamp.from(r.updatedAt()))
                .update() == 1;
    }

    @Override
    public boolean updateIfUnchanged(Resource r) {
        return jdbc.sql("""
                        UPDATE resource
                           SET zone_id = :zone, state = :state, version = version + 1, updated_at = :updatedAt,
                               low_battery_at = :lowBatteryAt
                         WHERE id = :id AND version = :version
                        """)
                .param("id", r.id().value())
                .param("zone", r.zone().value())
                .param("state", r.state().name())
                .param("updatedAt", Timestamp.from(r.updatedAt()))
                .param("lowBatteryAt", r.lowBatteryAt().map(Timestamp::from).orElse(null), Types.TIMESTAMP)
                .param("version", r.version())
                .update() == 1;
    }

    @Override
    public PageResult<Resource> findReservable(ReservableFilter filter, PageQuery page) {
        UUID zone = filter.zone().map(ZoneId::value).orElse(null);
        String type = filter.type().map(Enum::name).orElse(null);
        List<Resource> items = jdbc.sql("SELECT " + COLUMNS + " FROM resource " + RESERVABLE_WHERE
                        + " ORDER BY id LIMIT :limit OFFSET :offset")
                .param("state", ResourceState.AVAILABLE.name())
                .param("zone", zone)
                .param("type", type)
                .param("limit", page.size())
                .param("offset", (long) page.page() * page.size())
                .query((rs, row) -> toDomain(rs))
                .list();
        long total = jdbc.sql("SELECT COUNT(*) FROM resource " + RESERVABLE_WHERE)
                .param("state", ResourceState.AVAILABLE.name())
                .param("zone", zone)
                .param("type", type)
                .query(Long.class)
                .single();
        return new PageResult<>(items, page.page(), page.size(), total);
    }

    @Override
    public Map<ZoneId, Long> countAvailableByZone() {
        Map<ZoneId, Long> counts = new LinkedHashMap<>();
        jdbc.sql("""
                        SELECT zone_id, COUNT(*) FILTER (WHERE state = :state) AS available_count
                          FROM resource
                         GROUP BY zone_id
                        """)
                .param("state", ResourceState.AVAILABLE.name())
                .query((rs, row) -> Map.entry(
                        new ZoneId(rs.getObject("zone_id", UUID.class)),
                        rs.getLong("available_count")))
                .list()
                .forEach(entry -> counts.put(entry.getKey(), entry.getValue()));
        return counts;
    }

    private static Resource toDomain(ResultSet rs) throws SQLException {
        Timestamp lowBatteryAt = rs.getTimestamp("low_battery_at");
        return Resource.restore(
                new ResourceId(rs.getObject("id", UUID.class)),
                ResourceType.valueOf(rs.getString("type")),
                new ZoneId(rs.getObject("zone_id", UUID.class)),
                ResourceState.valueOf(rs.getString("state")),
                rs.getLong("version"),
                rs.getTimestamp("updated_at").toInstant(),
                lowBatteryAt == null ? null : lowBatteryAt.toInstant());
    }
}
