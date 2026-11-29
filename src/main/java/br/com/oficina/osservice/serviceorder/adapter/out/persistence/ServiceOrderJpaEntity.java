package br.com.oficina.osservice.serviceorder.adapter.out.persistence;

import br.com.oficina.osservice.customer.adapter.out.persistence.CustomerJpaEntity;
import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;
import br.com.oficina.osservice.shared.persistence.BaseJpaEntity;
import br.com.oficina.osservice.vehicle.adapter.out.persistence.VehicleJpaEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "service_orders")
class ServiceOrderJpaEntity extends BaseJpaEntity {
    @Column(nullable = false, unique = true)
    private String code;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private CustomerJpaEntity customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false)
    private VehicleJpaEntity vehicle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ServiceOrderStatus status = ServiceOrderStatus.RECEBIDA;

    @Column(name = "customer_notes")
    private String customerNotes;

    private String diagnosis;

    @Column(name = "budget_id")
    private String budgetId;

    @Column(name = "budget_total", precision = 12, scale = 2)
    private BigDecimal budgetTotal;

    @Column(name = "payment_status")
    private String paymentStatus;

    @Column(name = "status_reason")
    private String statusReason;

    @Column(name = "approved_at")
    private OffsetDateTime approvedAt;

    @Column(name = "started_at")
    private OffsetDateTime startedAt;

    @Column(name = "finalized_at")
    private OffsetDateTime finalizedAt;

    @Column(name = "delivered_at")
    private OffsetDateTime deliveredAt;

    @Column(name = "cancelled_at")
    private OffsetDateTime cancelledAt;

    @OneToMany(mappedBy = "serviceOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ServiceOrderStatusHistoryJpaEntity> history = new ArrayList<>();

    protected ServiceOrderJpaEntity() {}

    ServiceOrderJpaEntity(String code, CustomerJpaEntity customer, VehicleJpaEntity vehicle, String customerNotes) {
        this.code = code;
        this.customer = customer;
        this.vehicle = vehicle;
        this.customerNotes = customerNotes;
    }

    String getCode() { return code; }
    CustomerJpaEntity getCustomer() { return customer; }
    VehicleJpaEntity getVehicle() { return vehicle; }
    ServiceOrderStatus getStatus() { return status; }
    String getCustomerNotes() { return customerNotes; }
    String getDiagnosis() { return diagnosis; }
    String getBudgetId() { return budgetId; }
    BigDecimal getBudgetTotal() { return budgetTotal; }
    String getPaymentStatus() { return paymentStatus; }
    String getStatusReason() { return statusReason; }
    OffsetDateTime getApprovedAt() { return approvedAt; }
    OffsetDateTime getStartedAt() { return startedAt; }
    OffsetDateTime getFinalizedAt() { return finalizedAt; }
    OffsetDateTime getDeliveredAt() { return deliveredAt; }
    OffsetDateTime getCancelledAt() { return cancelledAt; }
    List<ServiceOrderStatusHistoryJpaEntity> getHistory() { return history; }

    void setStatus(ServiceOrderStatus status) { this.status = status; }
    void setDiagnosis(String diagnosis) { this.diagnosis = diagnosis; }
    void setBudgetId(String budgetId) { this.budgetId = budgetId; }
    void setBudgetTotal(BigDecimal budgetTotal) { this.budgetTotal = budgetTotal; }
    void setPaymentStatus(String paymentStatus) { this.paymentStatus = paymentStatus; }
    void setStatusReason(String statusReason) { this.statusReason = statusReason; }
    void setApprovedAt(OffsetDateTime approvedAt) { this.approvedAt = approvedAt; }
    void setStartedAt(OffsetDateTime startedAt) { this.startedAt = startedAt; }
    void setFinalizedAt(OffsetDateTime finalizedAt) { this.finalizedAt = finalizedAt; }
    void setDeliveredAt(OffsetDateTime deliveredAt) { this.deliveredAt = deliveredAt; }
    void setCancelledAt(OffsetDateTime cancelledAt) { this.cancelledAt = cancelledAt; }
}
