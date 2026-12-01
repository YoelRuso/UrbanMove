package com.urbanmove.reservations.adapter.out.persistence;

import com.urbanmove.reservations.domain.ReservationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

interface ReservationJpaRepository extends JpaRepository<ReservationEntity, UUID> {

    /**
     * Inserta la reserva salvo que choque con el índice único parcial {@code reservation_active_resource}.
     * Con {@code ON CONFLICT DO NOTHING} el choque no aborta la transacción: devuelve 0 filas.
     */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            INSERT INTO reservation (id, user_id, resource_id, zone_id, status, created_at, expires_at)
            VALUES (:id, :userId, :resourceId, :zoneId, :status, :createdAt, :expiresAt)
            ON CONFLICT (resource_id) WHERE status IN ('CREATED', 'CONFIRMED') DO NOTHING
            """)
    int insertIfResourceFree(@Param("id") UUID id, @Param("userId") UUID userId,
                             @Param("resourceId") UUID resourceId, @Param("zoneId") String zoneId,
                             @Param("status") String status, @Param("createdAt") Instant createdAt,
                             @Param("expiresAt") Instant expiresAt);

    /** Actualización condicional: solo cambia la fila si sigue en el estado esperado. */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE ReservationEntity r
               SET r.status = :status, r.confirmedAt = :confirmedAt, r.cancelledAt = :cancelledAt
             WHERE r.id = :id AND r.status = :expected
            """)
    int updateIfStatus(@Param("id") UUID id, @Param("expected") ReservationStatus expected,
                       @Param("status") ReservationStatus status, @Param("confirmedAt") Instant confirmedAt,
                       @Param("cancelledAt") Instant cancelledAt);

    Page<ReservationEntity> findByUserId(UUID userId, Pageable pageable);

    Page<ReservationEntity> findByUserIdAndStatus(UUID userId, ReservationStatus status, Pageable pageable);

    Page<ReservationEntity> findByStatus(ReservationStatus status, Pageable pageable);

    List<ReservationEntity> findByStatusAndExpiresAtLessThanEqualOrderByExpiresAtAsc(
            ReservationStatus status, Instant now, Pageable pageable);
}
