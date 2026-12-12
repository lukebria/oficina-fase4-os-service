package br.com.oficina.osservice.serviceorder.domain;

import br.com.oficina.osservice.customer.domain.Customer;
import br.com.oficina.osservice.shared.domain.BaseDomain;
import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;
import br.com.oficina.osservice.vehicle.domain.Vehicle;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Ordem de serviço no OS Service (Fase 4). Itens, preços e estoque não moram mais aqui: a OS guarda o resumo que
 * chega pelas respostas da saga (diagnóstico do Execution; orçamento e pagamento do Billing).
 */
public class ServiceOrder extends BaseDomain {
    private final String code;
    private final Customer customer;
    private final Vehicle vehicle;
    private ServiceOrderStatus status;
    private final String customerNotes;
    private String diagnosis;
    private String budgetId;
    private BigDecimal budgetTotal;
    private String paymentStatus;
    private String statusReason;
    private OffsetDateTime approvedAt;
    private OffsetDateTime startedAt;
    private OffsetDateTime finalizedAt;
    private OffsetDateTime deliveredAt;
    private OffsetDateTime cancelledAt;
    private final List<ServiceOrderStatusHistory> history = new ArrayList<>();

    public ServiceOrder(String code, Customer customer, Vehicle vehicle, String customerNotes) {
        this.code = code;
        this.customer = customer;
        this.vehicle = vehicle;
        this.customerNotes = customerNotes;
        this.status = ServiceOrderStatus.RECEBIDA;
        addHistory(ServiceOrderStatus.RECEBIDA, "OS recebida e registrada.");
    }

    @SuppressWarnings("java:S107") // reconstrução a partir da persistência: um parâmetro por coluna
    public ServiceOrder(Long id, OffsetDateTime createdAt, OffsetDateTime updatedAt,
                        String code, Customer customer, Vehicle vehicle, ServiceOrderStatus status, String customerNotes,
                        Snapshot snapshot) {
        super(id, createdAt, updatedAt);
        this.code = code;
        this.customer = customer;
        this.vehicle = vehicle;
        this.status = status;
        this.customerNotes = customerNotes;
        this.diagnosis = snapshot.diagnosis();
        this.budgetId = snapshot.budgetId();
        this.budgetTotal = snapshot.budgetTotal();
        this.paymentStatus = snapshot.paymentStatus();
        this.statusReason = snapshot.statusReason();
        this.approvedAt = snapshot.approvedAt();
        this.startedAt = snapshot.startedAt();
        this.finalizedAt = snapshot.finalizedAt();
        this.deliveredAt = snapshot.deliveredAt();
        this.cancelledAt = snapshot.cancelledAt();
    }

    /** Campos que mudam ao longo da saga, agrupados para a reconstrução a partir da persistência. */
    public record Snapshot(String diagnosis, String budgetId, BigDecimal budgetTotal, String paymentStatus,
                           String statusReason, OffsetDateTime approvedAt, OffsetDateTime startedAt,
                           OffsetDateTime finalizedAt, OffsetDateTime deliveredAt, OffsetDateTime cancelledAt) {}

    public Snapshot snapshot() {
        return new Snapshot(diagnosis, budgetId, budgetTotal, paymentStatus, statusReason,
                approvedAt, startedAt, finalizedAt, deliveredAt, cancelledAt);
    }

    /** Diagnóstico iniciado no Execution Service. */
    public void startDiagnosis() {
        changeStatus(ServiceOrderStatus.EM_DIAGNOSTICO, "Diagnóstico iniciado.");
    }

    /** Diagnóstico concluído pelo Execution (o status só muda quando o orçamento for gerado). */
    public void registerDiagnosis(String diagnosis) {
        this.diagnosis = diagnosis;
    }

    /** Orçamento gerado pelo Billing a partir do diagnóstico; OS aguarda a decisão do cliente. */
    public void registerBudget(String budgetId, BigDecimal budgetTotal) {
        this.budgetId = budgetId;
        this.budgetTotal = budgetTotal;
        changeStatus(ServiceOrderStatus.AGUARDANDO_APROVACAO, "Orçamento gerado e enviado para aprovação do cliente.");
    }

    public void approveBudget() {
        this.approvedAt = OffsetDateTime.now();
        changeStatus(ServiceOrderStatus.AGUARDANDO_PAGAMENTO, "Orçamento aprovado pelo cliente. Aguardando pagamento.");
    }

    public void rejectBudget(String reason) {
        this.statusReason = reason;
        changeStatus(ServiceOrderStatus.RECUSADA, reason == null || reason.isBlank() ? "Orçamento recusado pelo cliente." : reason);
    }

    /**
     * Situação do pagamento vinda do Billing. Não muda o status: depois do pagamento a OS continua em
     * AGUARDANDO_PAGAMENTO até o Execution reservar as peças e iniciar o serviço (decisão do plano 04.4).
     */
    public void registerPayment(String paymentStatus) {
        this.paymentStatus = paymentStatus;
    }

    /** Peças reservadas e serviço iniciado no Execution. */
    public void startExecution() {
        changeStatus(ServiceOrderStatus.EM_EXECUCAO, "Peças reservadas. Execução iniciada.");
    }

    public void finishExecution() {
        changeStatus(ServiceOrderStatus.FINALIZADA, "Execução finalizada.");
    }

    public void deliver() {
        changeStatus(ServiceOrderStatus.ENTREGUE, "Veículo entregue ao cliente.");
    }

    /** Resultado de uma compensação da saga. */
    public void cancel(String reason) {
        this.statusReason = reason;
        changeStatus(ServiceOrderStatus.CANCELADA, reason);
    }

    public void changeStatus(ServiceOrderStatus nextStatus, String comment) {
        ServiceOrderStatusPolicy.assertTransition(this.status, nextStatus);
        this.status = nextStatus;
        var now = OffsetDateTime.now();
        if (nextStatus == ServiceOrderStatus.EM_EXECUCAO && startedAt == null) startedAt = now;
        if (nextStatus == ServiceOrderStatus.FINALIZADA) finalizedAt = now;
        if (nextStatus == ServiceOrderStatus.ENTREGUE) deliveredAt = now;
        if (nextStatus == ServiceOrderStatus.CANCELADA) cancelledAt = now;
        addHistory(nextStatus, comment);
    }

    private void addHistory(ServiceOrderStatus status, String comment) {
        this.history.add(new ServiceOrderStatusHistory(this, status, comment));
    }

    public String getCode() { return code; }
    public Customer getCustomer() { return customer; }
    public Vehicle getVehicle() { return vehicle; }
    public ServiceOrderStatus getStatus() { return status; }
    public String getCustomerNotes() { return customerNotes; }
    public String getDiagnosis() { return diagnosis; }
    public String getBudgetId() { return budgetId; }
    public BigDecimal getBudgetTotal() { return budgetTotal; }
    public String getPaymentStatus() { return paymentStatus; }
    public String getStatusReason() { return statusReason; }
    public OffsetDateTime getApprovedAt() { return approvedAt; }
    public OffsetDateTime getStartedAt() { return startedAt; }
    public OffsetDateTime getFinalizedAt() { return finalizedAt; }
    public OffsetDateTime getDeliveredAt() { return deliveredAt; }
    public OffsetDateTime getCancelledAt() { return cancelledAt; }
    public List<ServiceOrderStatusHistory> getHistory() { return history; }
}
