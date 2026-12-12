package br.com.oficina.osservice.messaging.adapter.out.persistence;

import br.com.oficina.osservice.messaging.application.port.out.OutboxRepositoryPort;
import br.com.oficina.osservice.messaging.domain.OutboxMessage;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Component
class OutboxPersistenceAdapter implements OutboxRepositoryPort {
    private final OutboxJpaRepository jpaRepository;

    OutboxPersistenceAdapter(OutboxJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public OutboxMessage save(OutboxMessage message) {
        return toDomain(jpaRepository.save(toEntity(message)));
    }

    @Override
    public List<OutboxMessage> lockNextBatch(Instant now, int limit) {
        return jpaRepository.lockNextBatch(now, limit).stream().map(OutboxPersistenceAdapter::toDomain).toList();
    }

    @Override
    public int deleteSentBefore(Instant limit) {
        return jpaRepository.deleteSentBefore(limit);
    }

    static OutboxJpaEntity toEntity(OutboxMessage message) {
        var entity = OutboxJpaEntity.newInstance();
        entity.setId(message.getId());
        entity.setMessageId(message.getMessageId());
        entity.setDestination(message.getDestination());
        entity.setMessageType(message.getMessageType());
        entity.setSagaId(message.getSagaId());
        entity.setGroupId(message.getGroupId());
        entity.setCorrelationId(message.getCorrelationId());
        entity.setTraceparent(message.getTraceparent());
        entity.setPayload(message.getBody());
        entity.setStatus(message.getStatus());
        entity.setAttempts(message.getAttempts());
        entity.setNextAttemptAt(message.getNextAttemptAt());
        entity.setLastError(message.getLastError());
        entity.setCreatedAt(message.getCreatedAt());
        entity.setSentAt(message.getSentAt());
        return entity;
    }

    static OutboxMessage toDomain(OutboxJpaEntity entity) {
        return new OutboxMessage(entity.getId(), entity.getMessageId(), entity.getDestination(),
                entity.getMessageType(), entity.getSagaId(), entity.getGroupId(), entity.getCorrelationId(),
                entity.getTraceparent(), entity.getPayload(), entity.getStatus(), entity.getAttempts(),
                entity.getNextAttemptAt(), entity.getLastError(), entity.getCreatedAt(), entity.getSentAt());
    }
}
