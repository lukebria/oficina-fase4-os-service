package br.com.oficina.osservice.saga.application;

import br.com.oficina.osservice.customer.domain.Customer;
import br.com.oficina.osservice.messaging.application.port.out.SagaCommandPublisher;
import br.com.oficina.osservice.messaging.domain.MessageMetadata;
import br.com.oficina.osservice.messaging.domain.contract.ExecucaoFinalizada;
import br.com.oficina.osservice.saga.application.port.out.SagaRepositoryPort;
import br.com.oficina.osservice.saga.domain.SagaHistoryEntry;
import br.com.oficina.osservice.saga.domain.SagaInstance;
import br.com.oficina.osservice.saga.domain.SagaState;
import br.com.oficina.osservice.saga.domain.SagaStep;
import br.com.oficina.osservice.serviceorder.ServiceOrderFixtures;
import br.com.oficina.osservice.serviceorder.application.ServiceOrderStatusChanger;
import br.com.oficina.osservice.serviceorder.application.port.out.ServiceOrderRepositoryPort;
import br.com.oficina.osservice.serviceorder.domain.ServiceOrder;
import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;
import br.com.oficina.osservice.vehicle.domain.Vehicle;
import br.com.oficina.osservice.shared.config.SagaProperties;
import br.com.oficina.osservice.shared.observability.BusinessMetrics;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Casos de borda do orquestrador; os fluxos completos estão nos cenários BDD ({@code features/}). */
class SagaOrchestratorTest {
    private static final Instant NOW = Instant.parse("2026-12-12T12:00:00Z");

    private final SagaRepositoryPort sagas = mock(SagaRepositoryPort.class);
    private final ServiceOrderRepositoryPort serviceOrders = mock(ServiceOrderRepositoryPort.class);
    private final ServiceOrderStatusChanger statusChanger = mock(ServiceOrderStatusChanger.class);
    private final SagaCommandPublisher commands = mock(SagaCommandPublisher.class);
    private final BusinessMetrics metrics = mock(BusinessMetrics.class);
    private final SagaProperties properties = new SagaProperties(new SagaProperties.Timeouts(Duration.ofHours(48),
            Duration.ofMinutes(5), Duration.ofDays(7), Duration.ofHours(48), Duration.ofMinutes(10),
            Duration.ofMinutes(10)), 3, 30000, 50);
    private final SagaOrchestrator orchestrator = new SagaOrchestrator(sagas, serviceOrders, statusChanger, commands,
            metrics, properties, Clock.fixed(NOW, ZoneOffset.UTC));

    private static MessageMetadata metadata(UUID sagaId) {
        return new MessageMetadata(UUID.randomUUID(), "ExecucaoFinalizada", sagaId, "c", NOW);
    }

    private static SagaInstance saga(SagaState state, SagaStep step) {
        return new SagaInstance(UUID.randomUUID(), 1L, state, step, null, "c", null, null, List.of(), 0, null, 3L,
                NOW, NOW, null);
    }

    @Test
    void replyForUnknownSagaShouldBeIgnored() {
        var sagaId = UUID.randomUUID();
        when(sagas.findById(sagaId)).thenReturn(Optional.empty());

        orchestrator.handle(metadata(sagaId), new ExecucaoFinalizada(1L, NOW));

        verify(metrics).recordSagaReplyIgnored("ExecucaoFinalizada");
        verifyNoInteractions(commands, statusChanger);
    }

    @Test
    void timeoutOfUnknownOrNotOverdueSagaShouldDoNothing() {
        var unknown = UUID.randomUUID();
        when(sagas.findById(unknown)).thenReturn(Optional.empty());
        orchestrator.handleTimeout(unknown);

        var running = saga(SagaState.RUNNING, SagaStep.EM_EXECUCAO);
        when(sagas.findById(running.getId())).thenReturn(Optional.of(running));
        orchestrator.handleTimeout(running.getId());

        verify(sagas, never()).save(any());
        verifyNoInteractions(commands);
    }

    @Test
    void replyForSagaWhoseOrderVanishedShouldFail() {
        var saga = saga(SagaState.RUNNING, SagaStep.EM_EXECUCAO);
        when(sagas.findById(saga.getId())).thenReturn(Optional.of(saga));
        when(serviceOrders.findById(1L)).thenReturn(Optional.empty());

        var metadata = metadata(saga.getId());
        var reply = new ExecucaoFinalizada(1L, NOW);

        assertThatThrownBy(() -> orchestrator.handle(metadata, reply)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void ignoredReplyShouldOnlyBeRecordedInHistory() {
        var saga = saga(SagaState.COMPLETED, SagaStep.CONCLUIDA);
        when(sagas.findById(saga.getId())).thenReturn(Optional.of(saga));
        var customer = new Customer("João", "52998224725", "j@e.com", "1");
        var vehicle = new Vehicle(customer, "ABC1234", "Fiat", "Uno", 2020);
        var order = ServiceOrderFixtures.advanceTo(new ServiceOrder("OS-1", customer, vehicle, null),
                ServiceOrderStatus.FINALIZADA);
        when(serviceOrders.findById(1L)).thenReturn(Optional.of(order));

        orchestrator.handle(metadata(saga.getId()), new ExecucaoFinalizada(1L, NOW));

        var entries = ArgumentCaptor.forClass(List.class);
        verify(sagas).appendHistory(eq(saga.getId()), entries.capture());
        assertThat(((List<SagaHistoryEntry>) entries.getValue()).getFirst().kind())
                .isEqualTo(SagaHistoryEntry.Kind.REPLY_IGNORED);
        verify(sagas, never()).save(any());
        verify(metrics).recordSagaReplyIgnored("ExecucaoFinalizada");
    }
}
