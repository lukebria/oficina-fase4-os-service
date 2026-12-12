package br.com.oficina.osservice.messaging.application;

import br.com.oficina.osservice.messaging.application.port.out.DomainEventPublisher;
import br.com.oficina.osservice.messaging.application.port.out.OutboxRepositoryPort;
import br.com.oficina.osservice.messaging.application.port.out.SagaCommandPublisher;
import br.com.oficina.osservice.messaging.application.port.out.TraceContextPort;
import br.com.oficina.osservice.messaging.domain.Destination;
import br.com.oficina.osservice.messaging.domain.MessageCatalog;
import br.com.oficina.osservice.messaging.domain.MessageEnvelope;
import br.com.oficina.osservice.messaging.domain.OutboxMessage;
import br.com.oficina.osservice.messaging.domain.contract.CommandPayload;
import br.com.oficina.osservice.messaging.domain.contract.EventPayload;
import br.com.oficina.osservice.shared.observability.CorrelationId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

/**
 * Transactional outbox: monta o envelope e grava a mensagem na transação de quem chamou ({@code MANDATORY}), para
 * que ela só exista se a mudança de estado for confirmada. O envio fica com o {@link OutboxRelay}.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class OutboxWriter implements SagaCommandPublisher, DomainEventPublisher {
    static final String SOURCE = "oficina-fase4-os-service";

    private final OutboxRepositoryPort outbox;
    private final TraceContextPort traceContext;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public OutboxWriter(OutboxRepositoryPort outbox, TraceContextPort traceContext, JsonMapper jsonMapper, Clock clock) {
        this.outbox = outbox;
        this.traceContext = traceContext;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    @Override
    public UUID send(UUID sagaId, String correlationId, CommandPayload command) {
        Objects.requireNonNull(sagaId, "sagaId é obrigatório em comandos da saga");
        var destination = MessageCatalog.destinationOf(command);
        var resolvedCorrelation = CorrelationId.isValid(correlationId) ? correlationId : CorrelationId.currentOrNew();
        return write(destination, sagaId, sagaId.toString(), resolvedCorrelation, command);
    }

    @Override
    public UUID publish(String groupId, EventPayload event) {
        Objects.requireNonNull(groupId, "groupId é obrigatório no tópico FIFO");
        return write(Destination.OS_EVENTS, null, groupId, CorrelationId.currentOrNew(), event);
    }

    private UUID write(Destination destination, UUID sagaId, String groupId, String correlationId, Object payload) {
        var now = clock.instant();
        var messageId = UUID.randomUUID();
        var type = MessageCatalog.typeName(payload);
        var envelope = new MessageEnvelope(messageId, type, MessageCatalog.CONTRACT_VERSION, sagaId, correlationId,
                now, SOURCE, payload);
        var body = jsonMapper.writeValueAsString(envelope);
        var traceparent = traceContext.currentTraceparent().orElse(null);
        outbox.save(OutboxMessage.pending(messageId, destination, type, sagaId, groupId, correlationId, traceparent,
                body, now));
        return messageId;
    }
}
