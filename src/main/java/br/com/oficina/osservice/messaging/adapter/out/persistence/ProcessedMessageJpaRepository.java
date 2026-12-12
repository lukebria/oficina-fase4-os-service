package br.com.oficina.osservice.messaging.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

interface ProcessedMessageJpaRepository extends JpaRepository<ProcessedMessageJpaEntity, UUID> {

    @Modifying
    @Query("DELETE FROM ProcessedMessageJpaEntity p WHERE p.processedAt < :limit")
    int deleteProcessedBefore(@Param("limit") Instant limit);
}
