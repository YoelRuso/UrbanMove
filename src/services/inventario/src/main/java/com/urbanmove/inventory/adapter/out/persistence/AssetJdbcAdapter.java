package com.urbanmove.inventory.adapter.out.persistence;

import com.urbanmove.inventory.application.port.in.AssetFilter;
import com.urbanmove.inventory.application.port.in.PageQuery;
import com.urbanmove.inventory.application.port.in.PageResult;
import com.urbanmove.inventory.application.port.out.AssetRepository;
import com.urbanmove.inventory.domain.AdministrativeStatus;
import com.urbanmove.inventory.domain.Asset;
import com.urbanmove.inventory.domain.ResourceId;
import com.urbanmove.inventory.domain.ResourceType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Adaptador de salida JDBC: tabla {@code asset}. */
@Component
class AssetJdbcAdapter implements AssetRepository {

    private static final String COLUMNS = "id, type, model, purchased_at, administrative_status, registered_at";
    // Los filtros opcionales se resuelven en SQL con "parámetro nulo = sin filtro".
    private static final String FILTER_WHERE = """
            WHERE (CAST(:type AS VARCHAR) IS NULL OR type = :type)
              AND (CAST(:status AS VARCHAR) IS NULL OR administrative_status = :status)
            """;

    private final JdbcClient jdbc;

    AssetJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Asset> findById(ResourceId id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM asset WHERE id = :id")
                .param("id", id.value())
                .query((rs, row) -> toDomain(rs))
                .optional();
    }

    @Override
    public boolean insert(Asset a) {
        return jdbc.sql("""
                        INSERT INTO asset (id, type, model, purchased_at, administrative_status, registered_at)
                        VALUES (:id, :type, :model, :purchasedAt, :status, :registeredAt)
                        ON CONFLICT (id) DO NOTHING
                        """)
                .param("id", a.id().value())
                .param("type", a.type().name())
                .param("model", a.model())
                .param("purchasedAt", Timestamp.from(a.purchasedAt()))
                .param("status", a.administrativeStatus().name())
                .param("registeredAt", Timestamp.from(a.registeredAt()))
                .update() == 1;
    }

    @Override
    public PageResult<Asset> find(AssetFilter filter, PageQuery page) {
        String type = filter.type().map(Enum::name).orElse(null);
        String status = filter.status().map(Enum::name).orElse(null);
        // Primero las compras más recientes; el id desempata para que la paginación sea estable.
        List<Asset> items = jdbc.sql("SELECT " + COLUMNS + " FROM asset " + FILTER_WHERE
                        + " ORDER BY purchased_at DESC, id LIMIT :limit OFFSET :offset")
                .param("type", type)
                .param("status", status)
                .param("limit", page.size())
                .param("offset", (long) page.page() * page.size())
                .query((rs, row) -> toDomain(rs))
                .list();
        long total = jdbc.sql("SELECT COUNT(*) FROM asset " + FILTER_WHERE)
                .param("type", type)
                .param("status", status)
                .query(Long.class)
                .single();
        return new PageResult<>(items, page.page(), page.size(), total);
    }

    private static Asset toDomain(ResultSet rs) throws SQLException {
        return new Asset(
                new ResourceId(rs.getObject("id", UUID.class)),
                ResourceType.valueOf(rs.getString("type")),
                rs.getString("model"),
                rs.getTimestamp("purchased_at").toInstant(),
                AdministrativeStatus.valueOf(rs.getString("administrative_status")),
                rs.getTimestamp("registered_at").toInstant());
    }
}
