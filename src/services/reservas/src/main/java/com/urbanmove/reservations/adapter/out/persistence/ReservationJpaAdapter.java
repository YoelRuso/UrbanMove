package com.urbanmove.reservations.adapter.out.persistence;

import com.urbanmove.reservations.application.port.out.ReservationRepository;
import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ResourceId;
import com.urbanmove.reservations.domain.UserId;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Adaptador de salida JPA: traduce entre el agregado {@link Reservation} y la tabla {@code reservation}. */
@Component
class ReservationJpaAdapter implements ReservationRepository {

    private final ReservationJpaRepository jpa;

    ReservationJpaAdapter(ReservationJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public void save(Reservation reservation) {
        jpa.save(new ReservationEntity(
                reservation.id().value(),
                reservation.userId().value(),
                reservation.resourceId().value(),
                reservation.status(),
                reservation.createdAt(),
                reservation.expiresAt()));
    }

    @Override
    public Optional<Reservation> findById(ReservationId id) {
        return jpa.findById(id.value()).map(e -> Reservation.restore(
                new ReservationId(e.getId()),
                new UserId(e.getUserId()),
                new ResourceId(e.getResourceId()),
                e.getStatus(),
                e.getCreatedAt(),
                e.getExpiresAt()));
    }
}
