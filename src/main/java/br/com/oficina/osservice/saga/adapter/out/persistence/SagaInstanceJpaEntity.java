package br.com.oficina.osservice.saga.adapter.out.persistence;

import br.com.oficina.osservice.saga.domain.SagaState;
import br.com.oficina.osservice.saga.domain.SagaStep;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "saga_instance")
public class SagaInstanceJpaEntity {
    @Id
    private UUID id;

    @Column(name = "service_order_id", nullable = false, unique = true, updatable = false)
    private Long serviceOrderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SagaState state;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_step", nullable = false, length = 40)
    private SagaStep step;

    @Column(name = "deadline_at")
    private Instant deadlineAt;

    @Column(name = "correlation_id", length = 64, updatable = false)
    private String correlationId;

    @Column(name = "budget_id", length = 64)
    private String budgetId;

    @Column(name = "payment_id", length = 64)
    private String paymentId;

    @Column(name = "pending_compensations", length = 255)
    private String pendingCompensations;

    @Column(name = "compensation_attempts", nullable = false)
    private int compensationAttempts;

    @Column(name = "failure_reason", columnDefinition = "TEXT")
    private String failureReason;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    protected SagaInstanceJpaEntity() {
    }

    static SagaInstanceJpaEntity newInstance() {
        return new SagaInstanceJpaEntity();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public Long getServiceOrderId() { return serviceOrderId; }
    public void setServiceOrderId(Long serviceOrderId) { this.serviceOrderId = serviceOrderId; }
    public SagaState getState() { return state; }
    public void setState(SagaState state) { this.state = state; }
    public SagaStep getStep() { return step; }
    public void setStep(SagaStep step) { this.step = step; }
    public Instant getDeadlineAt() { return deadlineAt; }
    public void setDeadlineAt(Instant deadlineAt) { this.deadlineAt = deadlineAt; }
    public String getCorrelationId() { return correlationId; }
    public void setCorrelationId(String correlationId) { this.correlationId = correlationId; }
    public String getBudgetId() { return budgetId; }
    public void setBudgetId(String budgetId) { this.budgetId = budgetId; }
    public String getPaymentId() { return paymentId; }
    public void setPaymentId(String paymentId) { this.paymentId = paymentId; }
    public String getPendingCompensations() { return pendingCompensations; }
    public void setPendingCompensations(String pendingCompensations) { this.pendingCompensations = pendingCompensations; }
    public int getCompensationAttempts() { return compensationAttempts; }
    public void setCompensationAttempts(int compensationAttempts) { this.compensationAttempts = compensationAttempts; }
    public String getFailureReason() { return failureReason; }
    public void setFailureReason(String failureReason) { this.failureReason = failureReason; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public void setFinishedAt(Instant finishedAt) { this.finishedAt = finishedAt; }
}
