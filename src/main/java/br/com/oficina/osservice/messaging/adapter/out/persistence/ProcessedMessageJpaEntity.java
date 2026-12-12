package br.com.oficina.osservice.messaging.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "processed_message")
public class ProcessedMessageJpaEntity {
    @Id
    @Column(name = "message_id")
    private UUID messageId;

    @Column(name = "message_type", nullable = false, length = 60)
    private String messageType;

    @Column(name = "saga_id")
    private UUID sagaId;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;

    protected ProcessedMessageJpaEntity() {
    }

    ProcessedMessageJpaEntity(UUID messageId, String messageType, UUID sagaId, Instant processedAt) {
        this.messageId = messageId;
        this.messageType = messageType;
        this.sagaId = sagaId;
        this.processedAt = processedAt;
    }

    public UUID getMessageId() { return messageId; }
    public String getMessageType() { return messageType; }
    public UUID getSagaId() { return sagaId; }
    public Instant getProcessedAt() { return processedAt; }
}
