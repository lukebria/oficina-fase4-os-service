package br.com.oficina.osservice.saga.adapter.out.persistence;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface SagaInstanceJpaRepository extends JpaRepository<SagaInstanceJpaEntity, UUID> {

    Optional<SagaInstanceJpaEntity> findByServiceOrderId(Long serviceOrderId);

    @Query("SELECT s.id FROM SagaInstanceJpaEntity s "
            + "WHERE s.state IN (br.com.oficina.osservice.saga.domain.SagaState.RUNNING, "
            + "br.com.oficina.osservice.saga.domain.SagaState.COMPENSATING) "
            + "AND s.deadlineAt IS NOT NULL AND s.deadlineAt <= :now ORDER BY s.deadlineAt")
    List<UUID> findOverdue(@Param("now") Instant now, Pageable page);
}
