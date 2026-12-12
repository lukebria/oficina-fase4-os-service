package br.com.oficina.osservice.messaging.application;

import br.com.oficina.osservice.messaging.application.port.in.SagaReplyHandler;
import br.com.oficina.osservice.messaging.application.port.out.ProcessedMessageRepositoryPort;
import br.com.oficina.osservice.messaging.domain.MessageMetadata;
import br.com.oficina.osservice.messaging.domain.UnreadableMessageException;
import br.com.oficina.osservice.messaging.domain.contract.OrcamentoGerado;
import br.com.oficina.osservice.messaging.domain.contract.ReplyPayload;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReplyDispatcherTest {
    private static final UUID MESSAGE_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SAGA_ID = UUID.fromString("00000000-0000-0000-0000-0000000000aa");

    private final ProcessedMessageRepositoryPort processed = mock(ProcessedMessageRepositoryPort.class);
    private final SagaReplyHandler handler = mock(SagaReplyHandler.class);
    private final ReplyDispatcher dispatcher = new ReplyDispatcher(processed, handler, JsonMapper.builder().build());

    private static String envelope(String type, String sagaId, String payload) {
        return """
                {"messageId":"%s","type":"%s","version":1,"sagaId":%s,"correlationId":"corr",
                 "occurredAt":"2026-12-12T12:00:00Z","source":"oficina-fase4-billing-service","payload":%s}
                """.formatted(MESSAGE_ID, type, sagaId == null ? "null" : "\"" + sagaId + "\"", payload);
    }

    @Test
    void shouldDeliverNewReplyToHandler() {
        when(processed.registerIfAbsent(MESSAGE_ID, "OrcamentoGerado", SAGA_ID)).thenReturn(true);

        var result = dispatcher.dispatch(envelope("OrcamentoGerado", SAGA_ID.toString(),
                "{\"osId\":42,\"budgetId\":\"b-1\",\"total\":165.90,\"campoNovo\":\"ignorado\"}"));

        assertThat(result.outcome()).isEqualTo(ReplyDispatcher.Outcome.PROCESSED);
        var metadata = ArgumentCaptor.forClass(MessageMetadata.class);
        var reply = ArgumentCaptor.forClass(ReplyPayload.class);
        verify(handler).handle(metadata.capture(), reply.capture());
        assertThat(metadata.getValue().sagaId()).isEqualTo(SAGA_ID);
        assertThat(metadata.getValue().correlationId()).isEqualTo("corr");
        assertThat(reply.getValue()).isEqualTo(new OrcamentoGerado(42L, "b-1", new BigDecimal("165.90")));
    }

    @Test
    void duplicateShouldNotReachHandler() {
        when(processed.registerIfAbsent(any(), anyString(), any())).thenReturn(false);

        var result = dispatcher.dispatch(envelope("ReservaLiberada", SAGA_ID.toString(), "{\"osId\":42}"));

        assertThat(result.outcome()).isEqualTo(ReplyDispatcher.Outcome.DUPLICATE);
        verify(handler, never()).handle(any(), any());
    }

    @Test
    void invalidJsonShouldBeUnreadable() {
        assertThatThrownBy(() -> dispatcher.dispatch("não é json"))
                .isInstanceOf(UnreadableMessageException.class);
    }

    @Test
    void unknownTypeShouldBeUnreadable() {
        assertThatThrownBy(() -> dispatcher.dispatch(envelope("GerarOrcamento", SAGA_ID.toString(), "{}")))
                .isInstanceOf(UnreadableMessageException.class)
                .hasMessageContaining("GerarOrcamento");
    }

    @Test
    void missingSagaIdShouldBeUnreadable() {
        assertThatThrownBy(() -> dispatcher.dispatch(envelope("ReservaLiberada", null, "{\"osId\":42}")))
                .isInstanceOf(UnreadableMessageException.class);
        verify(processed, never()).registerIfAbsent(any(), anyString(), any());
    }

    @Test
    void invalidPayloadShouldBeUnreadable() {
        assertThatThrownBy(() -> dispatcher.dispatch(envelope("ExecucaoFalhou", SAGA_ID.toString(),
                "{\"osId\":42,\"reason\":\"MOTIVO_INEXISTENTE\"}")))
                .isInstanceOf(UnreadableMessageException.class);
    }

    @Test
    void handlerFailureShouldPropagate() {
        when(processed.registerIfAbsent(any(), anyString(), any())).thenReturn(true);
        org.mockito.Mockito.doThrow(new IllegalStateException("falhou")).when(handler).handle(any(), any());

        assertThatThrownBy(() -> dispatcher.dispatch(envelope("ReservaLiberada", SAGA_ID.toString(), "{\"osId\":42}")))
                .isInstanceOf(IllegalStateException.class);
    }
}
