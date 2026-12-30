package com.urbanmove.incidents.adapter.out.persistence;

import com.urbanmove.incidents.application.port.in.PageQuery;
import com.urbanmove.incidents.application.port.in.PageResult;
import com.urbanmove.incidents.application.port.out.IncidentRepository;
import com.urbanmove.incidents.domain.Incident;
import com.urbanmove.incidents.domain.IncidentStatus;
import com.urbanmove.incidents.domain.IncidentType;
import com.urbanmove.incidents.domain.UserId;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
class IncidentJdbcAdapter implements IncidentRepository {

    private static final String SELECT = """
            SELECT id, resource_id, type, description, status, reported_by, reported_at, resolved_by, resolved_at,
                   resolution
              FROM incident
            """;
    // El total debe respetar los mismos permisos y filtros que la página.
    private static final String FILTER = """
            WHERE (CAST(:reporter AS UUID) IS NULL OR reported_by = :reporter)
              AND (CAST(:status AS VARCHAR) IS NULL OR status = :status)
              AND (CAST(:resource AS UUID) IS NULL OR resource_id = :resource)
            """;

    private final JdbcClient jdbc;

    IncidentJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(Incident incident) {
        jdbc.sql("""
                        INSERT INTO incident (id, resource_id, type, description, status, reported_by, reported_at)
                        VALUES (:id, :resource, :type, :description, :status, :reporter, :reportedAt)
                        """)
                .param("id", incident.id())
                .param("resource", incident.resourceId())
                .param("type", incident.type().name())
                .param("description", incident.description())
                .param("status", incident.status().name())
                .param("reporter", incident.reportedBy().value())
                .param("reportedAt", Timestamp.from(incident.reportedAt()))
                .update();
    }

    @Override
    public Optional<Incident> findById(UUID id) {
        return jdbc.sql(SELECT + " WHERE id = :id").param("id", id).query((rs, row) -> toDomain(rs)).optional();
    }

    @Override
    public PageResult<Incident> find(Optional<UserId> reporter, Optional<IncidentStatus> status,
                                     Optional<UUID> resourceId, PageQuery page) {
        UUID reporterId = reporter.map(UserId::value).orElse(null);
        String statusName = status.map(Enum::name).orElse(null);
        List<Incident> items = jdbc.sql(SELECT + FILTER + " ORDER BY reported_at DESC, id LIMIT :limit OFFSET :offset")
                .param("reporter", reporterId)
                .param("status", statusName)
                .param("resource", resourceId.orElse(null))
                .param("limit", page.size())
                .param("offset", (long) page.page() * page.size())
                .query((rs, row) -> toDomain(rs))
                .list();
        long total = jdbc.sql("SELECT COUNT(*) FROM incident " + FILTER)
                .param("reporter", reporterId)
                .param("status", statusName)
                .param("resource", resourceId.orElse(null))
                .query(Long.class)
                .single();
        return new PageResult<>(items, page.page(), page.size(), total);
    }

    @Override
    public boolean updateIfStatus(Incident incident, IncidentStatus expected) {
        return jdbc.sql("""
                        UPDATE incident
                           SET status = :status, resolved_by = :operator, resolved_at = :resolvedAt,
                               resolution = :resolution
                         WHERE id = :id AND status = :expected
                        """)
                .param("id", incident.id())
                .param("expected", expected.name())
                .param("status", incident.status().name())
                .param("operator", incident.resolvedBy().value())
                .param("resolvedAt", Timestamp.from(incident.resolvedAt()))
                .param("resolution", incident.resolution())
                .update() == 1;
    }

    private static Incident toDomain(ResultSet rs) throws SQLException {
        UUID resolvedBy = rs.getObject("resolved_by", UUID.class);
        Timestamp resolvedAt = rs.getTimestamp("resolved_at");
        return new Incident(
                rs.getObject("id", UUID.class),
                rs.getObject("resource_id", UUID.class),
                IncidentType.valueOf(rs.getString("type")),
                rs.getString("description"),
                IncidentStatus.valueOf(rs.getString("status")),
                new UserId(rs.getObject("reported_by", UUID.class)),
                rs.getTimestamp("reported_at").toInstant(),
                resolvedBy == null ? null : new UserId(resolvedBy),
                resolvedAt == null ? null : resolvedAt.toInstant(),
                rs.getString("resolution"));
    }
}
