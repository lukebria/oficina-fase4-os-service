package br.com.oficina.osservice.serviceorder.domain;

import br.com.oficina.osservice.customer.domain.Customer;
import br.com.oficina.osservice.serviceorder.ServiceOrderFixtures;
import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;
import br.com.oficina.osservice.shared.exception.BusinessException;
import br.com.oficina.osservice.vehicle.domain.Vehicle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ServiceOrderTest {

    private ServiceOrder order;

    @BeforeEach
    void setUp() {
        var customer = new Customer("João Silva", "52998224725", "joao@email.com", "11999999999");
        var vehicle = new Vehicle(customer, "ABC1234", "Fiat", "Uno", 2020);
        order = new ServiceOrder("OS-1", customer, vehicle, "Barulho no motor");
    }

    @Test
    void shouldStartAsReceivedWithHistoryEntry() {
        assertThat(order.getStatus()).isEqualTo(ServiceOrderStatus.RECEBIDA);
        assertThat(order.getCode()).isEqualTo("OS-1");
        assertThat(order.getCustomerNotes()).isEqualTo("Barulho no motor");
        assertThat(order.getHistory()).singleElement()
                .satisfies(h -> assertThat(h.getStatus()).isEqualTo(ServiceOrderStatus.RECEBIDA));
        assertThat(order.getBudgetId()).isNull();
    }

    @Test
    void shouldWalkTheHappyPathOfTheSaga() {
        order.startDiagnosis();
        assertThat(order.getStatus()).isEqualTo(ServiceOrderStatus.EM_DIAGNOSTICO);

        order.registerDiagnosis("Troca de óleo");
        assertThat(order.getStatus()).isEqualTo(ServiceOrderStatus.EM_DIAGNOSTICO);
        order.registerBudget("BUD-1", new BigDecimal("250.00"));
        assertThat(order.getStatus()).isEqualTo(ServiceOrderStatus.AGUARDANDO_APROVACAO);
        assertThat(order.getDiagnosis()).isEqualTo("Troca de óleo");
        assertThat(order.getBudgetId()).isEqualTo("BUD-1");
        assertThat(order.getBudgetTotal()).isEqualByComparingTo("250.00");

        order.approveBudget();
        assertThat(order.getStatus()).isEqualTo(ServiceOrderStatus.AGUARDANDO_PAGAMENTO);
        assertThat(order.getApprovedAt()).isNotNull();

        order.registerPayment("APROVADO");
        assertThat(order.getPaymentStatus()).isEqualTo("APROVADO");
        assertThat(order.getStatus()).isEqualTo(ServiceOrderStatus.AGUARDANDO_PAGAMENTO);

        order.startExecution();
        assertThat(order.getStatus()).isEqualTo(ServiceOrderStatus.EM_EXECUCAO);
        assertThat(order.getStartedAt()).isNotNull();

        order.finishExecution();
        assertThat(order.getStatus()).isEqualTo(ServiceOrderStatus.FINALIZADA);
        assertThat(order.getFinalizedAt()).isNotNull();

        order.deliver();
        assertThat(order.getStatus()).isEqualTo(ServiceOrderStatus.ENTREGUE);
        assertThat(order.getDeliveredAt()).isNotNull();

        assertThat(order.getHistory()).extracting(ServiceOrderStatusHistory::getStatus).containsExactly(
                ServiceOrderStatus.RECEBIDA, ServiceOrderStatus.EM_DIAGNOSTICO, ServiceOrderStatus.AGUARDANDO_APROVACAO,
                ServiceOrderStatus.AGUARDANDO_PAGAMENTO, ServiceOrderStatus.EM_EXECUCAO, ServiceOrderStatus.FINALIZADA,
                ServiceOrderStatus.ENTREGUE);
    }

    @Test
    void shouldRecordReasonWhenBudgetIsRejected() {
        ServiceOrderFixtures.advanceTo(order, ServiceOrderStatus.AGUARDANDO_APROVACAO);

        order.rejectBudget("Muito caro");

        assertThat(order.getStatus()).isEqualTo(ServiceOrderStatus.RECUSADA);
        assertThat(order.getStatusReason()).isEqualTo("Muito caro");
        assertThat(order.getHistory().getLast().getComment()).isEqualTo("Muito caro");
    }

    @Test
    void shouldUseDefaultCommentWhenRejectionHasNoReason() {
        ServiceOrderFixtures.advanceTo(order, ServiceOrderStatus.AGUARDANDO_APROVACAO);

        order.rejectBudget(" ");

        assertThat(order.getHistory().getLast().getComment()).isEqualTo("Orçamento recusado pelo cliente.");
    }

    @Test
    void shouldCancelAsCompensationAndStampCancellationTime() {
        ServiceOrderFixtures.advanceTo(order, ServiceOrderStatus.EM_EXECUCAO);

        order.cancel("Peça sem estoque");

        assertThat(order.getStatus()).isEqualTo(ServiceOrderStatus.CANCELADA);
        assertThat(order.getStatusReason()).isEqualTo("Peça sem estoque");
        assertThat(order.getCancelledAt()).isNotNull();
    }

    @Test
    void shouldRejectSkippingSagaSteps() {
        assertThatThrownBy(() -> order.approveBudget()).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> order.deliver()).isInstanceOf(BusinessException.class);
        assertThat(order.getStatus()).isEqualTo(ServiceOrderStatus.RECEBIDA);
    }

    @Test
    void shouldNotCancelAfterFinalization() {
        ServiceOrderFixtures.advanceTo(order, ServiceOrderStatus.FINALIZADA);

        assertThatThrownBy(() -> order.cancel("tarde demais")).isInstanceOf(BusinessException.class);
    }

    @Test
    void shouldRebuildFromSnapshot() {
        var now = OffsetDateTime.now();
        var snapshot = new ServiceOrder.Snapshot("diag", "BUD-9", new BigDecimal("99.90"), "APPROVED", null,
                now, now, null, null, null);

        var rebuilt = new ServiceOrder(10L, now, now, "OS-10", order.getCustomer(), order.getVehicle(),
                ServiceOrderStatus.EM_EXECUCAO, "notas", snapshot);

        assertThat(rebuilt.getId()).isEqualTo(10L);
        assertThat(rebuilt.getStatus()).isEqualTo(ServiceOrderStatus.EM_EXECUCAO);
        assertThat(rebuilt.snapshot()).isEqualTo(snapshot);
        assertThat(rebuilt.getHistory()).isEmpty();
    }
}
