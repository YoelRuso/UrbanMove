package com.urbanmove.reservations.adapter.out.persistence;

import com.urbanmove.reservations.application.port.in.PageQuery;
import com.urbanmove.reservations.application.port.in.PageResult;
import com.urbanmove.reservations.application.port.out.ReservationRepository;
import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ReservationStatus;
import com.urbanmove.reservations.domain.ResourceId;
import com.urbanmove.reservations.domain.UserId;
import com.urbanmove.reservations.domain.ZoneRef;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Adaptador de salida JPA: traduce entre el agregado {@link Reservation} y la tabla {@code reservation}. */
@Component
class ReservationJpaAdapter implements ReservationRepository {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt");

    private final ReservationJpaRepository jpa;

    ReservationJpaAdapter(ReservationJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public boolean insertIfResourceFree(Reservation r) {
        return jpa.insertIfResourceFree(r.id().value(), r.userId().value(), r.resourceId().value(),
                r.zone().value(), r.status().name(), r.createdAt(), r.expiresAt()) == 1;
    }

    @Override
    public boolean updateIfStatus(Reservation r, ReservationStatus expected) {
        return jpa.updateIfStatus(r.id().value(), expected, r.status(),
                r.confirmedAt().orElse(null), r.cancelledAt().orElse(null)) == 1;
    }

    @Override
    public Optional<Reservation> findById(ReservationId id) {
        return jpa.findById(id.value()).map(ReservationJpaAdapter::toDomain);
    }

    @Override
    public PageResult<Reservation> find(Optional<UserId> user, Optional<ReservationStatus> status, PageQuery page) {
        Pageable pageable = PageRequest.of(page.page(), page.size(), NEWEST_FIRST);
        Page<ReservationEntity> result;
        if (user.isPresent() && status.isPresent()) {
            result = jpa.findByUserIdAndStatus(user.get().value(), status.get(), pageable);
        } else if (user.isPresent()) {
            result = jpa.findByUserId(user.get().value(), pageable);
        } else if (status.isPresent()) {
            result = jpa.findByStatus(status.get(), pageable);
        } else {
            result = jpa.findAll(pageable);
        }
        return new PageResult<>(result.map(ReservationJpaAdapter::toDomain).getContent(),
                page.page(), page.size(), result.getTotalElements());
    }

    @Override
    public List<Reservation> findDueForExpiration(Instant now, int limit) {
        return jpa.findByStatusAndExpiresAtLessThanEqualOrderByExpiresAtAsc(
                        ReservationStatus.CREATED, now, PageRequest.of(0, limit))
                .stream().map(ReservationJpaAdapter::toDomain).toList();
    }

    private static Reservation toDomain(ReservationEntity e) {
        return Reservation.restore(
                new ReservationId(e.getId()),
                new UserId(e.getUserId()),
                new ResourceId(e.getResourceId()),
                new ZoneRef(e.getZoneId()),
                e.getStatus(),
                e.getCreatedAt(),
                e.getExpiresAt(),
                e.getConfirmedAt(),
                e.getCancelledAt());
    }
}
