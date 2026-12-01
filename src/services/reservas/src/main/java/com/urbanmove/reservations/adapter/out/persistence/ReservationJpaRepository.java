package com.urbanmove.reservations.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

interface ReservationJpaRepository extends JpaRepository<ReservationEntity, UUID> {
}
