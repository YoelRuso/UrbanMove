package com.urbanmove.reservations.adapter.out.outbox;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

interface OutboxJpaRepository extends JpaRepository<OutboxEntity, UUID> {
}
