package br.com.oficina.osservice.saga.adapter.out.persistence;

import br.com.oficina.osservice.saga.domain.SagaHistoryEntry;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "saga_step_history")
public class SagaStepHistoryJpaEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "saga_id", nullable = false, updatable = false)
    private UUID sagaId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private SagaHistoryEntry.Kind kind;

    @Column(name = "message_type", length = 60, updatable = false)
    private String messageType;

    @Column(columnDefinition = "TEXT", updatable = false)
    private String detail;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected SagaStepHistoryJpaEntity() {
    }

    SagaStepHistoryJpaEntity(UUID sagaId, SagaHistoryEntry entry) {
        this.sagaId = sagaId;
        this.kind = entry.kind();
        this.messageType = entry.messageType();
        this.detail = entry.detail();
        this.occurredAt = entry.occurredAt();
    }

    SagaHistoryEntry toDomain() {
        return new SagaHistoryEntry(kind, messageType, detail, occurredAt);
    }

    public Long getId() { return id; }
    public UUID getSagaId() { return sagaId; }
}
