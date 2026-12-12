package br.com.oficina.osservice.saga.application.port.out;

import br.com.oficina.osservice.saga.domain.SagaHistoryEntry;
import br.com.oficina.osservice.saga.domain.SagaInstance;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SagaRepositoryPort {
    /** Grava com controle de versão: se outra transação alterou a saga antes, lança exceção de concorrência. */
    SagaInstance save(SagaInstance saga);

    Optional<SagaInstance> findById(UUID id);

    Optional<SagaInstance> findByServiceOrderId(Long serviceOrderId);

    /** Sagas em andamento ou compensando com prazo vencido, mais antigas primeiro. */
    List<UUID> findOverdue(Instant now, int limit);

    void appendHistory(UUID sagaId, List<SagaHistoryEntry> entries);

    List<SagaHistoryEntry> history(UUID sagaId);
}
