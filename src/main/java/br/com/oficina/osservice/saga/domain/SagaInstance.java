package br.com.oficina.osservice.saga.domain;

import br.com.oficina.osservice.messaging.domain.contract.CommandPayload;
import br.com.oficina.osservice.messaging.domain.contract.DiagnosticoConcluido;
import br.com.oficina.osservice.messaging.domain.contract.DiagnosticoIniciado;
import br.com.oficina.osservice.messaging.domain.contract.ExecucaoFalhou;
import br.com.oficina.osservice.messaging.domain.contract.ExecucaoFinalizada;
import br.com.oficina.osservice.messaging.domain.contract.ExecucaoIniciada;
import br.com.oficina.osservice.messaging.domain.contract.ExecutarServico;
import br.com.oficina.osservice.messaging.domain.contract.GerarOrcamento;
import br.com.oficina.osservice.messaging.domain.contract.IniciarDiagnostico;
import br.com.oficina.osservice.messaging.domain.contract.OrcamentoAprovado;
import br.com.oficina.osservice.messaging.domain.contract.OrcamentoGerado;
import br.com.oficina.osservice.messaging.domain.contract.OrcamentoRecusado;
import br.com.oficina.osservice.messaging.domain.contract.PagamentoConfirmado;
import br.com.oficina.osservice.messaging.domain.contract.PagamentoRecusado;
import br.com.oficina.osservice.messaging.domain.contract.ReplyPayload;
import br.com.oficina.osservice.saga.domain.SagaHistoryEntry.Kind;
import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Máquina de estados da saga da OS (plano 04.4), sem dependência de Spring ou banco: cada evento (resposta de outro
 * serviço ou prazo vencido) altera o agregado e devolve uma {@link SagaDecision} que o orquestrador aplica.
 * <p>
 * Fluxo feliz: diagnóstico → orçamento → aprovação → pagamento → execução. Falhas e prazos vencidos desfazem o que
 * já foi feito, na ordem inversa, e a saga só termina ({@link SagaState#COMPENSATED}) quando cada compensação é
 * confirmada.
 * <p>
 * {@code deadlineAt} e {@code finishedAt} são nulos de propósito (passo sem prazo, saga em andamento), por isso a
 * regra NullAssignment do PMD fica desligada aqui.
 */
@SuppressWarnings("PMD.NullAssignment")
public class SagaInstance {
    static final String PAYMENT_APPROVED = "APROVADO";
    static final String PAYMENT_REFUNDING = "ESTORNANDO";
    private static final String LATE_PAYMENT_REASON = "Pagamento confirmado após o cancelamento da OS";

    private final UUID id;
    private final Long serviceOrderId;
    private final String correlationId;
    private final Long version;
    private final Instant createdAt;
    private final List<Compensation> pendingCompensations;
    private SagaState state;
    private SagaStep step;
    private Instant deadlineAt;
    private String budgetId;
    private String paymentId;
    private int compensationAttempts;
    private String failureReason;
    private Instant updatedAt;
    private Instant finishedAt;

    @SuppressWarnings("java:S107") // reidratação a partir da persistência: um parâmetro por coluna
    public SagaInstance(UUID id, Long serviceOrderId, SagaState state, SagaStep step, Instant deadlineAt,
                        String correlationId, String budgetId, String paymentId,
                        List<Compensation> pendingCompensations, int compensationAttempts, String failureReason,
                        Long version, Instant createdAt, Instant updatedAt, Instant finishedAt) {
        this.id = id;
        this.serviceOrderId = serviceOrderId;
        this.state = state;
        this.step = step;
        this.deadlineAt = deadlineAt;
        this.correlationId = correlationId;
        this.budgetId = budgetId;
        this.paymentId = paymentId;
        this.pendingCompensations = new ArrayList<>(pendingCompensations);
        this.compensationAttempts = compensationAttempts;
        this.failureReason = failureReason;
        this.version = version;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.finishedAt = finishedAt;
    }

    /** Saga recém-criada e o primeiro comando ({@code IniciarDiagnostico}). */
    public record Start(SagaInstance saga, SagaDecision decision) {
    }

    public static Start start(UUID id, OrderView order, String correlationId, Instant now, SagaTimeouts timeouts) {
        var saga = new SagaInstance(id, order.osId(), SagaState.RUNNING, SagaStep.AGUARDANDO_DIAGNOSTICO,
                timeouts.deadlineFor(SagaStep.AGUARDANDO_DIAGNOSTICO, now), correlationId, null, null, List.of(), 0,
                null, null, now, now, null);
        var decision = new DecisionBuilder(now)
                .command(new IniciarDiagnostico(order.osId(), order.osCode(), order.vehicle(), order.customerNotes()))
                .history(Kind.STATE_CHANGED, "Saga iniciada: aguardando diagnóstico")
                .build();
        return new Start(saga, decision);
    }

    /** Aplica uma resposta de Billing ou Execution. */
    public SagaDecision onReply(ReplyPayload reply, OrderView order, Instant now, SagaTimeouts timeouts) {
        var compensation = Compensation.confirmedBy(reply);
        if (compensation.isPresent()) {
            return confirm(compensation.get(), now);
        }
        var b = new DecisionBuilder(now);
        return switch (reply) {
            case DiagnosticoIniciado r -> onDiagnosisStarted(order, b);
            case DiagnosticoConcluido r -> onDiagnosisFinished(r, order, b, timeouts);
            case OrcamentoGerado r -> onBudgetCreated(r, b, timeouts);
            case OrcamentoAprovado r -> onBudgetApproved(b, timeouts);
            case OrcamentoRecusado r -> onBudgetRejected(r, b, timeouts);
            case PagamentoConfirmado r -> onPaymentConfirmed(r, b, timeouts);
            case PagamentoRecusado r -> onPaymentRefused(r, b, timeouts);
            case ExecucaoIniciada r -> onExecutionStarted(b, timeouts);
            case ExecucaoFinalizada r -> onExecutionFinished(b);
            case ExecucaoFalhou r -> onExecutionFailed(r, b, timeouts);
            default -> SagaDecision.ignored("Resposta sem tratamento: " + reply.getClass().getSimpleName());
        };
    }

    /**
     * Prazo vencido: com a saga em andamento, compensa o que já foi feito; compensando, reenvia os comandos ainda sem
     * confirmação ou, esgotados os reenvios, desiste ({@link SagaState#FAILED}).
     */
    public SagaDecision onTimeout(Instant now, SagaTimeouts timeouts) {
        if (deadlineAt == null || now.isBefore(deadlineAt)) {
            return SagaDecision.none();
        }
        var b = new DecisionBuilder(now);
        if (state == SagaState.RUNNING) {
            var reason = "Prazo vencido em " + step;
            b.history(Kind.TIMEOUT, reason);
            return compensate(b, reason, new OrderUpdate.Cancel(reason), compensationsForTimeout(step), timeouts);
        }
        if (state == SagaState.COMPENSATING) {
            return retryCompensation(b, timeouts);
        }
        return SagaDecision.none();
    }

    private SagaDecision onDiagnosisStarted(OrderView order, DecisionBuilder b) {
        if (!runningAt(SagaStep.AGUARDANDO_DIAGNOSTICO) || order.status() != ServiceOrderStatus.RECEBIDA) {
            return unexpected();
        }
        return b.update(new OrderUpdate.StartDiagnosis()).build();
    }

    private SagaDecision onDiagnosisFinished(DiagnosticoConcluido reply, OrderView order, DecisionBuilder b,
                                             SagaTimeouts timeouts) {
        if (!runningAt(SagaStep.AGUARDANDO_DIAGNOSTICO)) {
            return unexpected();
        }
        if (order.status() == ServiceOrderStatus.RECEBIDA) {
            b.update(new OrderUpdate.StartDiagnosis());
        }
        b.update(new OrderUpdate.RegisterDiagnosis(reply.diagnosis()))
                .command(new GerarOrcamento(serviceOrderId, order.osCode(), order.customer(), reply.items()));
        return moveTo(SagaStep.AGUARDANDO_ORCAMENTO, b, timeouts);
    }

    private SagaDecision onBudgetCreated(OrcamentoGerado reply, DecisionBuilder b, SagaTimeouts timeouts) {
        if (!runningAt(SagaStep.AGUARDANDO_ORCAMENTO)) {
            return unexpected();
        }
        budgetId = reply.budgetId();
        b.update(new OrderUpdate.RegisterBudget(reply.budgetId(), reply.total()));
        return moveTo(SagaStep.AGUARDANDO_APROVACAO, b, timeouts);
    }

    private SagaDecision onBudgetApproved(DecisionBuilder b, SagaTimeouts timeouts) {
        if (!runningAt(SagaStep.AGUARDANDO_APROVACAO)) {
            return unexpected();
        }
        b.update(new OrderUpdate.ApproveBudget());
        return moveTo(SagaStep.AGUARDANDO_PAGAMENTO, b, timeouts);
    }

    private SagaDecision onBudgetRejected(OrcamentoRecusado reply, DecisionBuilder b, SagaTimeouts timeouts) {
        if (!runningAt(SagaStep.AGUARDANDO_APROVACAO)) {
            return unexpected();
        }
        var reason = "Orçamento recusado pelo cliente" + suffix(reply.reason());
        return compensate(b, reason, new OrderUpdate.RejectBudget(reason),
                List.of(Compensation.CANCELAR_ORCAMENTO, Compensation.CANCELAR_DIAGNOSTICO), timeouts);
    }

    private SagaDecision onPaymentConfirmed(PagamentoConfirmado reply, DecisionBuilder b, SagaTimeouts timeouts) {
        if (runningAt(SagaStep.AGUARDANDO_PAGAMENTO)) {
            paymentId = reply.paymentId();
            b.update(new OrderUpdate.RegisterPayment(PAYMENT_APPROVED))
                    .command(new ExecutarServico(serviceOrderId, budgetId));
            return moveTo(SagaStep.AGUARDANDO_INICIO_EXECUCAO, b, timeouts);
        }
        if (state == SagaState.COMPENSATING || state == SagaState.COMPENSATED || state == SagaState.FAILED) {
            return refundLatePayment(reply, b, timeouts);
        }
        return unexpected();
    }

    /** O cliente pagou depois de a OS ser cancelada: estorna, para ninguém ficar cobrado por um serviço cancelado. */
    private SagaDecision refundLatePayment(PagamentoConfirmado reply, DecisionBuilder b, SagaTimeouts timeouts) {
        paymentId = reply.paymentId();
        if (budgetId == null) {
            budgetId = reply.budgetId();
        }
        if (!pendingCompensations.contains(Compensation.ESTORNAR_PAGAMENTO)) {
            pendingCompensations.add(Compensation.ESTORNAR_PAGAMENTO);
        }
        state = SagaState.COMPENSATING;
        step = SagaStep.COMPENSANDO;
        compensationAttempts = 0;
        finishedAt = null;
        deadlineAt = timeouts.deadlineFor(SagaStep.COMPENSANDO, b.now);
        updatedAt = b.now;
        return b.update(new OrderUpdate.RegisterPayment(PAYMENT_REFUNDING))
                .command(Compensation.ESTORNAR_PAGAMENTO.command(serviceOrderId, budgetId, paymentId,
                        LATE_PAYMENT_REASON))
                .history(Kind.STATE_CHANGED, LATE_PAYMENT_REASON + ": estorno solicitado")
                .build();
    }

    private SagaDecision onPaymentRefused(PagamentoRecusado reply, DecisionBuilder b, SagaTimeouts timeouts) {
        if (!runningAt(SagaStep.AGUARDANDO_PAGAMENTO)) {
            return unexpected();
        }
        var reason = "Pagamento não realizado" + suffix(reply.reason() == null ? null : reply.reason().name());
        return compensate(b, reason, new OrderUpdate.Cancel(reason),
                List.of(Compensation.CANCELAR_ORCAMENTO, Compensation.CANCELAR_DIAGNOSTICO), timeouts);
    }

    private SagaDecision onExecutionStarted(DecisionBuilder b, SagaTimeouts timeouts) {
        if (!runningAt(SagaStep.AGUARDANDO_INICIO_EXECUCAO)) {
            return unexpected();
        }
        b.update(new OrderUpdate.StartExecution());
        return moveTo(SagaStep.EM_EXECUCAO, b, timeouts);
    }

    private SagaDecision onExecutionFinished(DecisionBuilder b) {
        if (!runningAt(SagaStep.EM_EXECUCAO)) {
            return unexpected();
        }
        state = SagaState.COMPLETED;
        step = SagaStep.CONCLUIDA;
        deadlineAt = null;
        finishedAt = b.now;
        updatedAt = b.now;
        return b.update(new OrderUpdate.FinishExecution())
                .history(Kind.STATE_CHANGED, "Saga concluída: serviço finalizado")
                .build();
    }

    private SagaDecision onExecutionFailed(ExecucaoFalhou reply, DecisionBuilder b, SagaTimeouts timeouts) {
        if (!runningAt(SagaStep.AGUARDANDO_INICIO_EXECUCAO) && !runningAt(SagaStep.EM_EXECUCAO)) {
            return unexpected();
        }
        var reason = "Falha na execução" + suffix(reply.reason() == null ? null : reply.reason().name())
                + suffix(reply.detail());
        return compensate(b, reason, new OrderUpdate.Cancel(reason), List.of(Compensation.LIBERAR_RESERVA,
                Compensation.ESTORNAR_PAGAMENTO, Compensation.CANCELAR_ORCAMENTO), timeouts);
    }

    private SagaDecision confirm(Compensation compensation, Instant now) {
        if (state != SagaState.COMPENSATING || !pendingCompensations.remove(compensation)) {
            return unexpected();
        }
        updatedAt = now;
        var b = new DecisionBuilder(now);
        if (pendingCompensations.isEmpty()) {
            state = SagaState.COMPENSATED;
            deadlineAt = null;
            finishedAt = now;
            b.history(Kind.STATE_CHANGED, "Compensação concluída: todas as etapas desfeitas e confirmadas");
        }
        return b.build();
    }

    private SagaDecision compensate(DecisionBuilder b, String reason, OrderUpdate orderUpdate,
                                    List<Compensation> compensations, SagaTimeouts timeouts) {
        state = SagaState.COMPENSATING;
        step = SagaStep.COMPENSANDO;
        failureReason = reason;
        pendingCompensations.clear();
        pendingCompensations.addAll(compensations);
        compensationAttempts = 0;
        deadlineAt = timeouts.deadlineFor(SagaStep.COMPENSANDO, b.now);
        updatedAt = b.now;
        b.update(orderUpdate).history(Kind.STATE_CHANGED, "Compensação iniciada: " + reason);
        compensations.forEach(c -> b.command(c.command(serviceOrderId, budgetId, paymentId, reason)));
        return b.build();
    }

    private SagaDecision retryCompensation(DecisionBuilder b, SagaTimeouts timeouts) {
        updatedAt = b.now;
        if (compensationAttempts >= timeouts.maxCompensationRetries()) {
            state = SagaState.FAILED;
            deadlineAt = null;
            finishedAt = b.now;
            failureReason = failureReason + " | compensação sem confirmação: " + pendingCompensations;
            return b.history(Kind.TIMEOUT, "Compensação sem confirmação após " + compensationAttempts + " reenvios")
                    .history(Kind.STATE_CHANGED, "Saga falhou: intervenção manual necessária")
                    .build();
        }
        compensationAttempts++;
        deadlineAt = timeouts.deadlineFor(SagaStep.COMPENSANDO, b.now);
        b.history(Kind.TIMEOUT, "Compensação sem confirmação: reenvio " + compensationAttempts);
        pendingCompensations.forEach(c -> b.command(c.command(serviceOrderId, budgetId, paymentId, failureReason)));
        return b.build();
    }

    private SagaDecision moveTo(SagaStep next, DecisionBuilder b, SagaTimeouts timeouts) {
        step = next;
        deadlineAt = timeouts.deadlineFor(next, b.now);
        updatedAt = b.now;
        return b.build();
    }

    @SuppressWarnings("PMD.ConfusingArgumentToVarargsMethod") // List.of com argumentos fixos, sem varargs
    private static List<Compensation> compensationsForTimeout(SagaStep step) {
        return switch (step) {
            case AGUARDANDO_DIAGNOSTICO -> List.of(Compensation.CANCELAR_DIAGNOSTICO);
            case AGUARDANDO_ORCAMENTO, AGUARDANDO_APROVACAO, AGUARDANDO_PAGAMENTO ->
                    List.of(Compensation.CANCELAR_ORCAMENTO, Compensation.CANCELAR_DIAGNOSTICO);
            case AGUARDANDO_INICIO_EXECUCAO, EM_EXECUCAO ->
                    List.of(Compensation.LIBERAR_RESERVA, Compensation.ESTORNAR_PAGAMENTO, Compensation.CANCELAR_ORCAMENTO);
            case CONCLUIDA, COMPENSANDO -> List.of();
        };
    }

    private boolean runningAt(SagaStep expected) {
        return state == SagaState.RUNNING && step == expected;
    }

    private SagaDecision unexpected() {
        return SagaDecision.ignored("Inesperada no estado " + state + "/" + step);
    }

    private static String suffix(String detail) {
        return detail == null || detail.isBlank() ? "" : ": " + detail;
    }

    public UUID getId() { return id; }
    public Long getServiceOrderId() { return serviceOrderId; }
    public SagaState getState() { return state; }
    public SagaStep getStep() { return step; }
    public Instant getDeadlineAt() { return deadlineAt; }
    public String getCorrelationId() { return correlationId; }
    public String getBudgetId() { return budgetId; }
    public String getPaymentId() { return paymentId; }
    public List<Compensation> getPendingCompensations() { return List.copyOf(pendingCompensations); }
    public int getCompensationAttempts() { return compensationAttempts; }
    public String getFailureReason() { return failureReason; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getFinishedAt() { return finishedAt; }

    /** Acumula a decisão de um evento. */
    private static final class DecisionBuilder {
        private final Instant now;
        private final List<OrderUpdate> updates = new ArrayList<>();
        private final List<CommandPayload> commands = new ArrayList<>();
        private final List<SagaHistoryEntry> entries = new ArrayList<>();

        private DecisionBuilder(Instant now) {
            this.now = now;
        }

        DecisionBuilder update(OrderUpdate update) {
            updates.add(update);
            return this;
        }

        DecisionBuilder command(CommandPayload command) {
            commands.add(command);
            return this;
        }

        DecisionBuilder history(Kind kind, String detail) {
            entries.add(new SagaHistoryEntry(kind, null, detail, now));
            return this;
        }

        SagaDecision build() {
            return new SagaDecision(updates, commands, entries, null);
        }
    }
}
