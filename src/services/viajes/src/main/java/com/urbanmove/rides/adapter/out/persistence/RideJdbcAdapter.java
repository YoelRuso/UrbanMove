package com.urbanmove.rides.adapter.out.persistence;

import com.urbanmove.rides.application.port.in.PageQuery;
import com.urbanmove.rides.application.port.in.PageResult;
import com.urbanmove.rides.application.port.out.RideRepository;
import com.urbanmove.rides.domain.Money;
import com.urbanmove.rides.domain.ReservationId;
import com.urbanmove.rides.domain.ResourceId;
import com.urbanmove.rides.domain.Ride;
import com.urbanmove.rides.domain.RideId;
import com.urbanmove.rides.domain.RideStatus;
import com.urbanmove.rides.domain.UserId;
import com.urbanmove.rides.domain.ZoneId;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/** Adaptador de salida JDBC: tabla {@code ride}, con escrituras condicionales. */
@Component
class RideJdbcAdapter implements RideRepository {

    private static final String COLUMNS = """
            id, user_id, resource_id, reservation_id, status, origin_zone_id, destination_zone_id, started_at,
            finished_at, duration_seconds, cost_amount, cost_currency""";
    // Los filtros opcionales se resuelven en SQL con "parámetro nulo = sin filtro".
    private static final String FILTER = """
            WHERE (CAST(:user AS UUID) IS NULL OR user_id = :user)
              AND (CAST(:status AS VARCHAR) IS NULL OR status = :status)
            """;

    private final JdbcClient jdbc;

    RideJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean insertIfFree(Ride ride) {
        // ON CONFLICT DO NOTHING: si el recurso ya tiene un viaje en curso o la reserva ya se usó, devuelve
        // 0 filas sin abortar la transacción, y la aplicación responde con un error controlado.
        return jdbc.sql("""
                        INSERT INTO ride (id, user_id, resource_id, reservation_id, status, origin_zone_id, started_at)
                        VALUES (:id, :user, :resource, :reservation, :status, :origin, :startedAt)
                        ON CONFLICT DO NOTHING
                        """)
                .param("id", ride.id().value())
                .param("user", ride.userId().value())
                .param("resource", ride.resourceId().value())
                .param("reservation", ride.reservationId().map(ReservationId::value).orElse(null))
                .param("status", ride.status().name())
                .param("origin", ride.originZone().value())
                .param("startedAt", Timestamp.from(ride.startedAt()))
                .update() == 1;
    }

    @Override
    public boolean existsForReservation(ReservationId reservation) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM ride WHERE reservation_id = :reservation)")
                .param("reservation", reservation.value())
                .query(Boolean.class)
                .single();
    }

    @Override
    public Optional<Ride> findById(RideId id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM ride WHERE id = :id")
                .param("id", id.value())
                .query((rs, row) -> toDomain(rs))
                .optional();
    }

    @Override
    public boolean updateIfStatus(Ride ride, RideStatus expected) {
        Money cost = ride.preliminaryCost().orElse(null);
        return jdbc.sql("""
                        UPDATE ride
                           SET status = :status, destination_zone_id = :destination, finished_at = :finishedAt,
                               duration_seconds = :duration, cost_amount = :amount, cost_currency = :currency
                         WHERE id = :id AND status = :expected
                        """)
                .param("id", ride.id().value())
                .param("expected", expected.name())
                .param("status", ride.status().name())
                .param("destination", ride.destinationZone().map(ZoneId::value).orElse(null))
                .param("finishedAt", ride.finishedAt().map(Timestamp::from).orElse(null))
                .param("duration", ride.durationSeconds().orElse(null))
                .param("amount", cost == null ? null : cost.amount())
                .param("currency", cost == null ? null : cost.currency())
                .update() == 1;
    }

    @Override
    public PageResult<Ride> find(Optional<UserId> user, Optional<RideStatus> status, PageQuery page) {
        UUID userId = user.map(UserId::value).orElse(null);
        String statusName = status.map(Enum::name).orElse(null);
        List<Ride> items = jdbc.sql("SELECT " + COLUMNS + " FROM ride " + FILTER
                        + " ORDER BY started_at DESC, id LIMIT :limit OFFSET :offset")
                .param("user", userId)
                .param("status", statusName)
                .param("limit", page.size())
                .param("offset", (long) page.page() * page.size())
                .query((rs, row) -> toDomain(rs))
                .list();
        long total = jdbc.sql("SELECT COUNT(*) FROM ride " + FILTER)
                .param("user", userId)
                .param("status", statusName)
                .query(Long.class)
                .single();
        return new PageResult<>(items, page.page(), page.size(), total);
    }

    private static Ride toDomain(ResultSet rs) throws SQLException {
        BigDecimal amount = rs.getBigDecimal("cost_amount");
        return Ride.restore(
                new RideId(rs.getObject("id", UUID.class)),
                new UserId(rs.getObject("user_id", UUID.class)),
                new ResourceId(rs.getObject("resource_id", UUID.class)),
                nullable(rs.getObject("reservation_id", UUID.class), ReservationId::new),
                new ZoneId(rs.getObject("origin_zone_id", UUID.class)),
                rs.getTimestamp("started_at").toInstant(),
                RideStatus.valueOf(rs.getString("status")),
                nullable(rs.getObject("destination_zone_id", UUID.class), ZoneId::new),
                nullable(rs.getTimestamp("finished_at"), Timestamp::toInstant),
                rs.getObject("duration_seconds", Long.class),
                amount == null ? null : new Money(amount, rs.getString("cost_currency")));
    }

    private static <T, R> R nullable(T value, Function<T, R> mapper) {
        return value == null ? null : mapper.apply(value);
    }
}
