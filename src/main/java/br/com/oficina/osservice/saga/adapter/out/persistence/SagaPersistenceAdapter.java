package br.com.oficina.osservice.saga.adapter.out.persistence;

import br.com.oficina.osservice.saga.application.port.out.SagaRepositoryPort;
import br.com.oficina.osservice.saga.domain.Compensation;
import br.com.oficina.osservice.saga.domain.SagaHistoryEntry;
import br.com.oficina.osservice.saga.domain.SagaInstance;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
class SagaPersistenceAdapter implements SagaRepositoryPort {
    private static final String SEPARATOR = ",";

    private final SagaInstanceJpaRepository sagas;
    private final SagaStepHistoryJpaRepository historyEntries;

    SagaPersistenceAdapter(SagaInstanceJpaRepository sagas, SagaStepHistoryJpaRepository history) {
        this.sagas = sagas;
        this.historyEntries = history;
    }

    /**
     * A versão vem do domínio: {@code null} insere; com valor, o merge do Hibernate compara com a do banco e lança
     * exceção de concorrência se outra transação gravou antes.
     */
    @Override
    public SagaInstance save(SagaInstance saga) {
        return toDomain(sagas.saveAndFlush(toEntity(saga)));
    }

    @Override
    public Optional<SagaInstance> findById(UUID id) {
        return sagas.findById(id).map(SagaPersistenceAdapter::toDomain);
    }

    @Override
    public Optional<SagaInstance> findByServiceOrderId(Long serviceOrderId) {
        return sagas.findByServiceOrderId(serviceOrderId).map(SagaPersistenceAdapter::toDomain);
    }

    @Override
    public List<UUID> findOverdue(Instant now, int limit) {
        return sagas.findOverdue(now, PageRequest.of(0, limit));
    }

    @Override
    public void appendHistory(UUID sagaId, List<SagaHistoryEntry> entries) {
        historyEntries.saveAll(entries.stream().map(entry -> new SagaStepHistoryJpaEntity(sagaId, entry)).toList());
    }

    @Override
    public List<SagaHistoryEntry> history(UUID sagaId) {
        return historyEntries.findBySagaIdOrderByIdAsc(sagaId).stream().map(SagaStepHistoryJpaEntity::toDomain).toList();
    }

    static SagaInstanceJpaEntity toEntity(SagaInstance saga) {
        var entity = SagaInstanceJpaEntity.newInstance();
        entity.setId(saga.getId());
        entity.setServiceOrderId(saga.getServiceOrderId());
        entity.setState(saga.getState());
        entity.setStep(saga.getStep());
        entity.setDeadlineAt(saga.getDeadlineAt());
        entity.setCorrelationId(saga.getCorrelationId());
        entity.setBudgetId(saga.getBudgetId());
        entity.setPaymentId(saga.getPaymentId());
        entity.setPendingCompensations(saga.getPendingCompensations().isEmpty() ? null
                : saga.getPendingCompensations().stream().map(Enum::name).collect(Collectors.joining(SEPARATOR)));
        entity.setCompensationAttempts(saga.getCompensationAttempts());
        entity.setFailureReason(saga.getFailureReason());
        entity.setVersion(saga.getVersion());
        entity.setCreatedAt(saga.getCreatedAt());
        entity.setUpdatedAt(saga.getUpdatedAt());
        entity.setFinishedAt(saga.getFinishedAt());
        return entity;
    }

    static SagaInstance toDomain(SagaInstanceJpaEntity entity) {
        var pending = entity.getPendingCompensations() == null || entity.getPendingCompensations().isBlank()
                ? List.<Compensation>of()
                : Arrays.stream(entity.getPendingCompensations().split(SEPARATOR)).map(Compensation::valueOf).toList();
        return new SagaInstance(entity.getId(), entity.getServiceOrderId(), entity.getState(), entity.getStep(),
                entity.getDeadlineAt(), entity.getCorrelationId(), entity.getBudgetId(), entity.getPaymentId(),
                pending, entity.getCompensationAttempts(), entity.getFailureReason(), entity.getVersion(),
                entity.getCreatedAt(), entity.getUpdatedAt(), entity.getFinishedAt());
    }
}
