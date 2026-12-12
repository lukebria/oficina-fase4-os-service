package br.com.oficina.osservice.saga.domain;

import br.com.oficina.osservice.messaging.domain.MessageCatalog;
import br.com.oficina.osservice.messaging.domain.contract.BudgetItem;
import br.com.oficina.osservice.messaging.domain.contract.CancelarOrcamento;
import br.com.oficina.osservice.messaging.domain.contract.CommandPayload;
import br.com.oficina.osservice.messaging.domain.contract.CustomerInfo;
import br.com.oficina.osservice.messaging.domain.contract.DiagnosticoCancelado;
import br.com.oficina.osservice.messaging.domain.contract.DiagnosticoConcluido;
import br.com.oficina.osservice.messaging.domain.contract.DiagnosticoIniciado;
import br.com.oficina.osservice.messaging.domain.contract.EstornarPagamento;
import br.com.oficina.osservice.messaging.domain.contract.ExecucaoFalhou;
import br.com.oficina.osservice.messaging.domain.contract.ExecucaoFinalizada;
import br.com.oficina.osservice.messaging.domain.contract.ExecucaoIniciada;
import br.com.oficina.osservice.messaging.domain.contract.ExecutarServico;
import br.com.oficina.osservice.messaging.domain.contract.ExecutionFailureReason;
import br.com.oficina.osservice.messaging.domain.contract.GerarOrcamento;
import br.com.oficina.osservice.messaging.domain.contract.IniciarDiagnostico;
import br.com.oficina.osservice.messaging.domain.contract.ItemType;
import br.com.oficina.osservice.messaging.domain.contract.OrcamentoAprovado;
import br.com.oficina.osservice.messaging.domain.contract.OrcamentoCancelado;
import br.com.oficina.osservice.messaging.domain.contract.OrcamentoGerado;
import br.com.oficina.osservice.messaging.domain.contract.OrcamentoRecusado;
import br.com.oficina.osservice.messaging.domain.contract.PagamentoConfirmado;
import br.com.oficina.osservice.messaging.domain.contract.PagamentoEstornado;
import br.com.oficina.osservice.messaging.domain.contract.PagamentoRecusado;
import br.com.oficina.osservice.messaging.domain.contract.PaymentFailureReason;
import br.com.oficina.osservice.messaging.domain.contract.ReplyPayload;
import br.com.oficina.osservice.messaging.domain.contract.ReservaLiberada;
import br.com.oficina.osservice.messaging.domain.contract.VehicleInfo;
import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SagaInstanceTest {
    private static final Instant T0 = Instant.parse("2026-12-12T12:00:00Z");
    private static final long OS_ID = 42L;
    private static final SagaTimeouts TIMEOUTS = new SagaTimeouts(Duration.ofHours(48), Duration.ofMinutes(5),
            Duration.ofDays(7), Duration.ofHours(48), Duration.ofMinutes(10), Duration.ofMinutes(10), 3);
    private static final List<BudgetItem> ITEMS = List.of(
            new BudgetItem(ItemType.SERVICE, "svc-1", "Troca de óleo", 1, new BigDecimal("120.00")));

    private SagaInstance saga;
    private ServiceOrderStatus osStatus;
    private Instant now;

    @BeforeEach
    void setUp() {
        now = T0;
        osStatus = ServiceOrderStatus.RECEBIDA;
        var start = SagaInstance.start(UUID.randomUUID(), view(), "corr-1", now, TIMEOUTS);
        saga = start.saga();
        assertThat(types(start.decision().commands())).containsExactly("IniciarDiagnostico");
        var command = (IniciarDiagnostico) start.decision().commands().getFirst();
        assertThat(command.vehicle().plate()).isEqualTo("ABC1D23");
    }

    private OrderView view() {
        return new OrderView(OS_ID, "OS-1", osStatus, new VehicleInfo("ABC1D23", "Fiat", "Uno", 2020),
                new CustomerInfo(7L, "João", "52998224725", "joao@email.com"), "Barulho");
    }

    private SagaDecision reply(ReplyPayload payload) {
        now = now.plusSeconds(1);
        var decision = saga.onReply(payload, view(), now, TIMEOUTS);
        decision.orderUpdates().forEach(this::trackStatus);
        return decision;
    }

    private void trackStatus(OrderUpdate update) {
        osStatus = switch (update) {
            case OrderUpdate.StartDiagnosis u -> ServiceOrderStatus.EM_DIAGNOSTICO;
            case OrderUpdate.RegisterBudget u -> ServiceOrderStatus.AGUARDANDO_APROVACAO;
            case OrderUpdate.ApproveBudget u -> ServiceOrderStatus.AGUARDANDO_PAGAMENTO;
            case OrderUpdate.StartExecution u -> ServiceOrderStatus.EM_EXECUCAO;
            case OrderUpdate.FinishExecution u -> ServiceOrderStatus.FINALIZADA;
            case OrderUpdate.RejectBudget u -> ServiceOrderStatus.RECUSADA;
            case OrderUpdate.Cancel u -> ServiceOrderStatus.CANCELADA;
            case OrderUpdate.RegisterDiagnosis u -> osStatus;
            case OrderUpdate.RegisterPayment u -> osStatus;
        };
    }

    private SagaDecision timeout() {
        now = saga.getDeadlineAt().plusSeconds(1);
        var decision = saga.onTimeout(now, TIMEOUTS);
        decision.orderUpdates().forEach(this::trackStatus);
        return decision;
    }

    private static List<String> types(List<CommandPayload> commands) {
        return commands.stream().map(MessageCatalog::typeName).toList();
    }

    private void advanceToPayment() {
        reply(new DiagnosticoIniciado(OS_ID, now));
        reply(new DiagnosticoConcluido(OS_ID, "Óleo vencido", ITEMS));
        reply(new OrcamentoGerado(OS_ID, "b-1", new BigDecimal("120.00")));
        reply(new OrcamentoAprovado(OS_ID, "b-1", now));
    }

    private void advanceToExecutionStart() {
        advanceToPayment();
        reply(new PagamentoConfirmado(OS_ID, "b-1", "mp-1", new BigDecimal("120.00")));
    }

    @Test
    void happyPathShouldWalkEveryStepWithItsDeadline() {
        assertThat(saga.getState()).isEqualTo(SagaState.RUNNING);
        assertThat(saga.getStep()).isEqualTo(SagaStep.AGUARDANDO_DIAGNOSTICO);
        assertThat(saga.getDeadlineAt()).isEqualTo(T0.plus(Duration.ofHours(48)));

        assertThat(reply(new DiagnosticoIniciado(OS_ID, now)).orderUpdates())
                .containsExactly(new OrderUpdate.StartDiagnosis());

        var diagnosed = reply(new DiagnosticoConcluido(OS_ID, "Óleo vencido", ITEMS));
        assertThat(diagnosed.orderUpdates()).containsExactly(new OrderUpdate.RegisterDiagnosis("Óleo vencido"));
        var budgetCommand = (GerarOrcamento) diagnosed.commands().getFirst();
        assertThat(budgetCommand.items()).isEqualTo(ITEMS);
        assertThat(budgetCommand.customer().email()).isEqualTo("joao@email.com");
        assertThat(saga.getStep()).isEqualTo(SagaStep.AGUARDANDO_ORCAMENTO);
        assertThat(saga.getDeadlineAt()).isEqualTo(now.plus(Duration.ofMinutes(5)));

        reply(new OrcamentoGerado(OS_ID, "b-1", new BigDecimal("120.00")));
        assertThat(saga.getBudgetId()).isEqualTo("b-1");
        assertThat(saga.getStep()).isEqualTo(SagaStep.AGUARDANDO_APROVACAO);

        reply(new OrcamentoAprovado(OS_ID, "b-1", now));
        assertThat(osStatus).isEqualTo(ServiceOrderStatus.AGUARDANDO_PAGAMENTO);

        var paid = reply(new PagamentoConfirmado(OS_ID, "b-1", "mp-1", new BigDecimal("120.00")));
        assertThat(paid.orderUpdates()).containsExactly(new OrderUpdate.RegisterPayment("APROVADO"));
        assertThat(paid.commands()).containsExactly(new ExecutarServico(OS_ID, "b-1"));
        assertThat(osStatus).isEqualTo(ServiceOrderStatus.AGUARDANDO_PAGAMENTO);
        assertThat(saga.getPaymentId()).isEqualTo("mp-1");

        reply(new ExecucaoIniciada(OS_ID, now));
        assertThat(osStatus).isEqualTo(ServiceOrderStatus.EM_EXECUCAO);
        assertThat(saga.getDeadlineAt()).isNull();

        reply(new ExecucaoFinalizada(OS_ID, now));
        assertThat(osStatus).isEqualTo(ServiceOrderStatus.FINALIZADA);
        assertThat(saga.getState()).isEqualTo(SagaState.COMPLETED);
        assertThat(saga.getStep()).isEqualTo(SagaStep.CONCLUIDA);
        assertThat(saga.getFinishedAt()).isEqualTo(now);
    }

    @Test
    void diagnosisFinishedWithoutStartedShouldPassThroughEmDiagnostico() {
        var decision = reply(new DiagnosticoConcluido(OS_ID, "x", ITEMS));

        assertThat(decision.orderUpdates()).containsExactly(new OrderUpdate.StartDiagnosis(),
                new OrderUpdate.RegisterDiagnosis("x"));
    }

    @Test
    void budgetRejectedShouldCompensateAndWaitForConfirmations() {
        reply(new DiagnosticoConcluido(OS_ID, "x", ITEMS));
        reply(new OrcamentoGerado(OS_ID, "b-1", BigDecimal.TEN));

        var decision = reply(new OrcamentoRecusado(OS_ID, "b-1", "Caro demais"));

        assertThat(osStatus).isEqualTo(ServiceOrderStatus.RECUSADA);
        assertThat(types(decision.commands())).containsExactly("CancelarOrcamento", "CancelarDiagnostico");
        assertThat(((CancelarOrcamento) decision.commands().getFirst()).budgetId()).isEqualTo("b-1");
        assertThat(saga.getState()).isEqualTo(SagaState.COMPENSATING);
        assertThat(saga.getFailureReason()).contains("Caro demais");

        reply(new OrcamentoCancelado(OS_ID, "b-1"));
        assertThat(saga.getState()).isEqualTo(SagaState.COMPENSATING);
        assertThat(saga.getPendingCompensations()).containsExactly(Compensation.CANCELAR_DIAGNOSTICO);

        reply(new DiagnosticoCancelado(OS_ID));
        assertThat(saga.getState()).isEqualTo(SagaState.COMPENSATED);
        assertThat(saga.getDeadlineAt()).isNull();
        assertThat(saga.getFinishedAt()).isNotNull();
    }

    @Test
    void paymentRefusedShouldCancelOrder() {
        advanceToPayment();

        var decision = reply(new PagamentoRecusado(OS_ID, "b-1", PaymentFailureReason.EXPIRADO));

        assertThat(osStatus).isEqualTo(ServiceOrderStatus.CANCELADA);
        assertThat(types(decision.commands())).containsExactly("CancelarOrcamento", "CancelarDiagnostico");
        assertThat(saga.getFailureReason()).contains("EXPIRADO");
    }

    @Test
    void executionFailureShouldReleasePartsRefundAndCancelBudget() {
        advanceToExecutionStart();

        var decision = reply(new ExecucaoFalhou(OS_ID, ExecutionFailureReason.SEM_ESTOQUE, "filtro"));

        assertThat(osStatus).isEqualTo(ServiceOrderStatus.CANCELADA);
        assertThat(types(decision.commands())).containsExactly("LiberarReserva", "EstornarPagamento",
                "CancelarOrcamento");
        assertThat(decision.commands().get(1)).isEqualTo(new EstornarPagamento(OS_ID, "b-1", "mp-1",
                saga.getFailureReason()));

        reply(new ReservaLiberada(OS_ID));
        reply(new PagamentoEstornado(OS_ID, "mp-1"));
        reply(new OrcamentoCancelado(OS_ID, "b-1"));
        assertThat(saga.getState()).isEqualTo(SagaState.COMPENSATED);
    }

    @Test
    void executionFailureDuringExecutionShouldAlsoCompensate() {
        advanceToExecutionStart();
        reply(new ExecucaoIniciada(OS_ID, now));

        reply(new ExecucaoFalhou(OS_ID, ExecutionFailureReason.ERRO_EXECUCAO, null));

        assertThat(saga.getState()).isEqualTo(SagaState.COMPENSATING);
        assertThat(saga.getFailureReason()).isEqualTo("Falha na execução: ERRO_EXECUCAO");
    }

    @ParameterizedTest
    @EnumSource(value = SagaStep.class, names = {"AGUARDANDO_DIAGNOSTICO", "AGUARDANDO_ORCAMENTO",
            "AGUARDANDO_APROVACAO", "AGUARDANDO_PAGAMENTO", "AGUARDANDO_INICIO_EXECUCAO"})
    void timeoutInEachStepShouldUndoWhatWasDone(SagaStep step) {
        switch (step) {
            case AGUARDANDO_ORCAMENTO -> reply(new DiagnosticoConcluido(OS_ID, "x", ITEMS));
            case AGUARDANDO_APROVACAO -> {
                reply(new DiagnosticoConcluido(OS_ID, "x", ITEMS));
                reply(new OrcamentoGerado(OS_ID, "b-1", BigDecimal.TEN));
            }
            case AGUARDANDO_PAGAMENTO -> advanceToPayment();
            case AGUARDANDO_INICIO_EXECUCAO -> advanceToExecutionStart();
            default -> { /* já está no diagnóstico */ }
        }
        assertThat(saga.getStep()).isEqualTo(step);

        var decision = timeout();

        assertThat(osStatus).isEqualTo(ServiceOrderStatus.CANCELADA);
        assertThat(saga.getState()).isEqualTo(SagaState.COMPENSATING);
        assertThat(decision.history()).extracting(SagaHistoryEntry::kind).contains(SagaHistoryEntry.Kind.TIMEOUT);
        var expected = switch (step) {
            case AGUARDANDO_DIAGNOSTICO -> List.of("CancelarDiagnostico");
            case AGUARDANDO_INICIO_EXECUCAO -> List.of("LiberarReserva", "EstornarPagamento", "CancelarOrcamento");
            default -> List.of("CancelarOrcamento", "CancelarDiagnostico");
        };
        assertThat(types(decision.commands())).isEqualTo(expected);
    }

    @Test
    void timeoutBeforeDeadlineOrWithoutDeadlineShouldDoNothing() {
        assertThat(saga.onTimeout(T0.plusSeconds(60), TIMEOUTS).isEmpty()).isTrue();

        advanceToExecutionStart();
        reply(new ExecucaoIniciada(OS_ID, now));
        assertThat(saga.onTimeout(now.plus(Duration.ofDays(30)), TIMEOUTS).isEmpty()).isTrue();
    }

    @Test
    void unconfirmedCompensationShouldBeResentThenFail() {
        reply(new DiagnosticoConcluido(OS_ID, "x", ITEMS));
        timeout();
        reply(new OrcamentoCancelado(OS_ID, null));

        for (var attempt = 1; attempt <= 3; attempt++) {
            var resent = timeout();
            assertThat(types(resent.commands())).containsExactly("CancelarDiagnostico");
            assertThat(saga.getCompensationAttempts()).isEqualTo(attempt);
            assertThat(saga.getState()).isEqualTo(SagaState.COMPENSATING);
        }

        var failed = timeout();

        assertThat(failed.commands()).isEmpty();
        assertThat(saga.getState()).isEqualTo(SagaState.FAILED);
        assertThat(saga.getFailureReason()).contains("CANCELAR_DIAGNOSTICO");
        assertThat(saga.onTimeout(now.plus(Duration.ofDays(1)), TIMEOUTS).isEmpty()).isTrue();
    }

    @Test
    void latePaymentAfterCancellationShouldBeRefunded() {
        advanceToPayment();
        timeout();
        reply(new OrcamentoCancelado(OS_ID, "b-1"));
        reply(new DiagnosticoCancelado(OS_ID));
        assertThat(saga.getState()).isEqualTo(SagaState.COMPENSATED);

        var decision = reply(new PagamentoConfirmado(OS_ID, "b-1", "mp-9", BigDecimal.TEN));

        assertThat(decision.commands()).containsExactly(new EstornarPagamento(OS_ID, "b-1", "mp-9",
                "Pagamento confirmado após o cancelamento da OS"));
        assertThat(decision.orderUpdates()).containsExactly(new OrderUpdate.RegisterPayment("ESTORNANDO"));
        assertThat(saga.getState()).isEqualTo(SagaState.COMPENSATING);
        assertThat(saga.getFinishedAt()).isNull();

        reply(new PagamentoEstornado(OS_ID, "mp-9"));
        assertThat(saga.getState()).isEqualTo(SagaState.COMPENSATED);
    }

    @Test
    void latePaymentWhileCompensatingShouldJoinPendingCompensations() {
        advanceToPayment();
        reply(new PagamentoRecusado(OS_ID, "b-1", PaymentFailureReason.RECUSADO));

        reply(new PagamentoConfirmado(OS_ID, null, "mp-2", BigDecimal.TEN));
        reply(new PagamentoConfirmado(OS_ID, null, "mp-2", BigDecimal.TEN));

        assertThat(saga.getPendingCompensations()).containsExactly(Compensation.CANCELAR_ORCAMENTO,
                Compensation.CANCELAR_DIAGNOSTICO, Compensation.ESTORNAR_PAGAMENTO);
        assertThat(saga.getBudgetId()).isEqualTo("b-1");
    }

    @Test
    void unexpectedRepliesShouldBeIgnoredWithoutChanges() {
        var stepBefore = saga.getStep();

        assertThat(reply(new ExecucaoFinalizada(OS_ID, now)).isIgnored()).isTrue();
        assertThat(reply(new OrcamentoAprovado(OS_ID, "b", now)).ignoredReason()).contains("RUNNING");
        assertThat(reply(new DiagnosticoCancelado(OS_ID)).isIgnored()).isTrue();
        assertThat(reply(new PagamentoConfirmado(OS_ID, "b", "p", BigDecimal.ONE)).isIgnored()).isTrue();
        assertThat(reply(new OrcamentoGerado(OS_ID, "b", BigDecimal.ONE)).isIgnored()).isTrue();
        assertThat(reply(new OrcamentoRecusado(OS_ID, "b", null)).isIgnored()).isTrue();
        assertThat(reply(new PagamentoRecusado(OS_ID, "b", null)).isIgnored()).isTrue();
        assertThat(reply(new ExecucaoIniciada(OS_ID, now)).isIgnored()).isTrue();
        assertThat(reply(new ExecucaoFalhou(OS_ID, null, null)).isIgnored()).isTrue();
        assertThat(saga.getStep()).isEqualTo(stepBefore);

        reply(new DiagnosticoIniciado(OS_ID, now));
        assertThat(reply(new DiagnosticoIniciado(OS_ID, now)).isIgnored()).isTrue();

        reply(new DiagnosticoConcluido(OS_ID, "x", ITEMS));
        assertThat(reply(new DiagnosticoConcluido(OS_ID, "x", ITEMS)).isIgnored()).isTrue();
    }

    @Test
    void finishedSagaShouldIgnoreTimeouts() {
        advanceToExecutionStart();
        reply(new ExecucaoIniciada(OS_ID, now));
        reply(new ExecucaoFinalizada(OS_ID, now));

        assertThat(saga.getState().isFinished()).isTrue();
        assertThat(SagaState.RUNNING.isFinished()).isFalse();
        assertThat(saga.getVersion()).isNull();
        assertThat(saga.getCorrelationId()).isEqualTo("corr-1");
        assertThat(saga.getCreatedAt()).isEqualTo(T0);
        assertThat(saga.getUpdatedAt()).isEqualTo(now);
    }

    @Test
    void deadlineTableShouldMatchThePlan() {
        assertThat(TIMEOUTS.deadlineFor(SagaStep.AGUARDANDO_APROVACAO, T0)).isEqualTo(T0.plus(Duration.ofDays(7)));
        assertThat(TIMEOUTS.deadlineFor(SagaStep.AGUARDANDO_INICIO_EXECUCAO, T0))
                .isEqualTo(T0.plus(Duration.ofMinutes(10)));
        assertThat(TIMEOUTS.deadlineFor(SagaStep.EM_EXECUCAO, T0)).isNull();
        assertThat(TIMEOUTS.deadlineFor(SagaStep.CONCLUIDA, T0)).isNull();
        assertThat(SagaDecision.none().isEmpty()).isTrue();
    }
}
