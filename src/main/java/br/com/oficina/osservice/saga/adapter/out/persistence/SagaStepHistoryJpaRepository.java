package br.com.oficina.osservice.saga.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface SagaStepHistoryJpaRepository extends JpaRepository<SagaStepHistoryJpaEntity, Long> {
    List<SagaStepHistoryJpaEntity> findBySagaIdOrderByIdAsc(UUID sagaId);
}
