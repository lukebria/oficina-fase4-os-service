package br.com.oficina.osservice.messaging.application;

import br.com.oficina.osservice.messaging.application.port.out.OutboxRepositoryPort;
import br.com.oficina.osservice.messaging.application.port.out.TraceContextPort;
import br.com.oficina.osservice.messaging.domain.Destination;
import br.com.oficina.osservice.messaging.domain.OutboxMessage;
import br.com.oficina.osservice.messaging.domain.OutboxStatus;
import br.com.oficina.osservice.messaging.domain.contract.ExecutarServico;
import br.com.oficina.osservice.messaging.domain.contract.OrdemServicoStatusAlterado;
import br.com.oficina.osservice.shared.observability.CorrelationId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OutboxWriterTest {
    private static final Instant NOW = Instant.parse("2026-12-12T12:00:00Z");

    private final OutboxRepositoryPort outbox = mock(OutboxRepositoryPort.class);
    private final TraceContextPort traceContext = mock(TraceContextPort.class);
    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final OutboxWriter writer = new OutboxWriter(outbox, traceContext, jsonMapper,
            Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void setUp() {
        when(outbox.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(traceContext.currentTraceparent()).thenReturn(Optional.empty());
    }

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    private OutboxMessage saved() {
        var captor = ArgumentCaptor.forClass(OutboxMessage.class);
        verify(outbox).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void sendShouldWriteCommandToItsQueueGroupedBySaga() {
        var sagaId = UUID.randomUUID();
        when(traceContext.currentTraceparent()).thenReturn(Optional.of("00-abc-def-01"));

        var messageId = writer.send(sagaId, "corr-1", new ExecutarServico(42L, "b-1"));

        var message = saved();
        assertThat(message.getMessageId()).isEqualTo(messageId);
        assertThat(message.getDestination()).isEqualTo(Destination.EXECUTION_COMMANDS);
        assertThat(message.getMessageType()).isEqualTo("ExecutarServico");
        assertThat(message.getSagaId()).isEqualTo(sagaId);
        assertThat(message.getGroupId()).isEqualTo(sagaId.toString());
        assertThat(message.getCorrelationId()).isEqualTo("corr-1");
        assertThat(message.getTraceparent()).isEqualTo("00-abc-def-01");
        assertThat(message.getStatus()).isEqualTo(OutboxStatus.PENDING);

        var body = jsonMapper.readTree(message.getBody());
        assertThat(body.get("messageId").asString()).isEqualTo(messageId.toString());
        assertThat(body.get("type").asString()).isEqualTo("ExecutarServico");
        assertThat(body.get("version").asInt()).isEqualTo(1);
        assertThat(body.get("sagaId").asString()).isEqualTo(sagaId.toString());
        assertThat(body.get("source").asString()).isEqualTo("oficina-fase4-os-service");
        assertThat(body.get("payload").get("osId").asLong()).isEqualTo(42L);
        assertThat(body.get("payload").get("budgetId").asString()).isEqualTo("b-1");
    }

    @Test
    void sendShouldFallBackToRequestCorrelationIdOrGenerateOne() {
        MDC.put(CorrelationId.MDC_KEY, "da-requisicao");
        writer.send(UUID.randomUUID(), null, new ExecutarServico(1L, "b"));
        assertThat(saved().getCorrelationId()).isEqualTo("da-requisicao");
    }

    @Test
    void sendShouldGenerateCorrelationIdWhenNoneIsAvailable() {
        writer.send(UUID.randomUUID(), "inválido com espaço", new ExecutarServico(1L, "b"));
        assertThat(CorrelationId.isValid(saved().getCorrelationId())).isTrue();
    }

    @Test
    void sendShouldRequireSagaId() {
        assertThatThrownBy(() -> writer.send(null, "c", new ExecutarServico(1L, "b")))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void publishShouldWriteEventToTopicWithoutSaga() {
        writer.publish("os-42", new OrdemServicoStatusAlterado(42L, "OS-1", null, "RECEBIDA", null, NOW));

        var message = saved();
        assertThat(message.getDestination()).isEqualTo(Destination.OS_EVENTS);
        assertThat(message.getSagaId()).isNull();
        assertThat(message.getGroupId()).isEqualTo("os-42");
        assertThat(message.getMessageType()).isEqualTo("OrdemServicoStatusAlterado");
    }

    @Test
    void publishShouldRequireGroupId() {
        var event = new OrdemServicoStatusAlterado(42L, "OS-1", null, "RECEBIDA", null, NOW);
        assertThatThrownBy(() -> writer.publish(null, event)).isInstanceOf(NullPointerException.class);
    }
}
