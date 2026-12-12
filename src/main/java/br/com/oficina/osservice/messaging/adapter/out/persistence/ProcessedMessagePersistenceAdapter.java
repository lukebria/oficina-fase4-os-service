package br.com.oficina.osservice.messaging.adapter.out.persistence;

import br.com.oficina.osservice.messaging.application.port.out.ProcessedMessageRepositoryPort;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Component
class ProcessedMessagePersistenceAdapter implements ProcessedMessageRepositoryPort {
    private final ProcessedMessageJpaRepository jpaRepository;
    private final EntityManager entityManager;
    private final Clock clock;

    ProcessedMessagePersistenceAdapter(ProcessedMessageJpaRepository jpaRepository, EntityManager entityManager,
                                       Clock clock) {
        this.jpaRepository = jpaRepository;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    /**
     * {@code persist} (e não {@code save}/merge) força um INSERT: se outra réplica processar a mesma mensagem ao
     * mesmo tempo, a chave primária rejeita a segunda e a transação dela volta atrás.
     */
    @Override
    public boolean registerIfAbsent(UUID messageId, String messageType, UUID sagaId) {
        if (jpaRepository.existsById(messageId)) {
            return false;
        }
        entityManager.persist(new ProcessedMessageJpaEntity(messageId, messageType, sagaId, clock.instant()));
        entityManager.flush();
        return true;
    }

    @Override
    public int deleteProcessedBefore(Instant limit) {
        return jpaRepository.deleteProcessedBefore(limit);
    }
}
