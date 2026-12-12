package br.com.oficina.osservice.saga.application;

import br.com.oficina.osservice.saga.application.port.out.SagaRepositoryPort;
import br.com.oficina.osservice.shared.config.SagaProperties;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SagaTimeoutHandlerTest {
    private static final Instant NOW = Instant.parse("2026-12-12T12:00:00Z");

    private final SagaRepositoryPort sagas = mock(SagaRepositoryPort.class);
    private final SagaOrchestrator orchestrator = mock(SagaOrchestrator.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private final SagaProperties properties = new SagaProperties(new SagaProperties.Timeouts(Duration.ofHours(48),
            Duration.ofMinutes(5), Duration.ofDays(7), Duration.ofHours(48), Duration.ofMinutes(10),
            Duration.ofMinutes(10)), 3, 30000, 50);
    private final SagaTimeoutHandler handler = new SagaTimeoutHandler(sagas, orchestrator, transactions, properties,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void shouldHandleEachOverdueSagaInItsOwnTransactionAndSurviveFailures() {
        var ok = UUID.randomUUID();
        var conflict = UUID.randomUUID();
        var broken = UUID.randomUUID();
        when(sagas.findOverdue(NOW, 50)).thenReturn(List.of(conflict, broken, ok));
        doAnswer(inv -> {
            inv.<java.util.function.Consumer<org.springframework.transaction.TransactionStatus>>getArgument(0)
                    .accept(new SimpleTransactionStatus());
            return null;
        }).when(transactions).executeWithoutResult(any());
        doThrow(new OptimisticLockingFailureException("versão")).when(orchestrator).handleTimeout(conflict);
        doThrow(new IllegalStateException("bug")).when(orchestrator).handleTimeout(broken);

        assertThat(handler.handleOverdue()).isEqualTo(1);

        verify(orchestrator).handleTimeout(ok);
    }
}
