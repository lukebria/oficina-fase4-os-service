package br.com.oficina.osservice.saga.adapter;

import br.com.oficina.osservice.saga.application.port.in.SagaQueryUseCase;
import br.com.oficina.osservice.saga.application.port.out.SagaRepositoryPort;
import br.com.oficina.osservice.serviceorder.application.port.in.CreateServiceOrderCommand;
import br.com.oficina.osservice.serviceorder.application.port.in.ServiceOrderUseCase;
import br.com.oficina.osservice.shared.config.SagaProperties;
import br.com.oficina.osservice.shared.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Persistência da saga com Spring + H2: abrir a OS cria a saga na mesma transação, e duas gravações a partir da
 * mesma versão (uma resposta e um timeout ao mesmo tempo) não passam as duas.
 */
@SpringBootTest
@ActiveProfiles("test")
class SagaPersistenceIntegrationTest {

    private static final SagaProperties TIMEOUTS = new SagaProperties(new SagaProperties.Timeouts(
            Duration.ofHours(48), Duration.ofMinutes(5), Duration.ofDays(7), Duration.ofHours(48),
            Duration.ofMinutes(10), Duration.ofMinutes(10)), 3, 30000, 50);

    @Autowired
    ServiceOrderUseCase serviceOrders;
    @Autowired
    SagaRepositoryPort sagas;
    @Autowired
    SagaQueryUseCase queries;
    @Autowired
    TransactionTemplate tx;

    private Long openOrder() {
        return serviceOrders.create(new CreateServiceOrderCommand(
                "52998224725",
                new CreateServiceOrderCommand.CustomerData("João Silva", "joao@email.com", "11999999999"),
                new CreateServiceOrderCommand.VehicleData("PER" + (1000 + (int) (System.nanoTime() % 9000)),
                        "Fiat", "Uno", 2020),
                null)).getId();
    }

    @Test
    void openingOrderShouldCreateSagaWithTimeline() {
        var osId = openOrder();

        var view = queries.findByServiceOrder(osId);

        assertThat(view.saga().getVersion()).isNotNull();
        assertThat(view.orderStatus().name()).isEqualTo("RECEBIDA");
        assertThat(view.history()).extracting(entry -> entry.kind().name())
                .containsExactly("STATE_CHANGED", "COMMAND_SENT");
        assertThat(sagas.findById(view.saga().getId())).isPresent();
    }

    @Test
    void staleVersionShouldBeRejected() {
        var osId = openOrder();
        var first = sagas.findByServiceOrderId(osId).orElseThrow();
        var stale = sagas.findByServiceOrderId(osId).orElseThrow();

        tx.executeWithoutResult(status -> {
            first.onTimeout(Instant.now().plus(Duration.ofHours(49)), TIMEOUTS.toDomain());
            sagas.save(first);
        });

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> sagas.save(stale)))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void unknownOrderShouldReturnNotFound() {
        assertThatThrownBy(() -> queries.findByServiceOrder(-1L)).isInstanceOf(BusinessException.class);
    }
}
