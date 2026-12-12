package br.com.oficina.osservice.messaging.application;

import br.com.oficina.osservice.messaging.application.port.in.SagaReplyHandler;
import br.com.oficina.osservice.messaging.application.port.out.ProcessedMessageRepositoryPort;
import br.com.oficina.osservice.messaging.domain.MessageCatalog;
import br.com.oficina.osservice.messaging.domain.MessageEnvelope;
import br.com.oficina.osservice.messaging.domain.MessageMetadata;
import br.com.oficina.osservice.messaging.domain.UnreadableMessageException;
import br.com.oficina.osservice.messaging.domain.contract.ReplyPayload;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Interpreta uma resposta da fila da saga e a entrega ao {@link SagaReplyHandler}, uma única vez por
 * {@code messageId}: o registro em {@code processed_message} e o efeito do handler são gravados na mesma transação.
 */
@Service
public class ReplyDispatcher {

    /** Desfecho do processamento; em ambos os casos a mensagem pode ser apagada da fila. */
    public enum Outcome { PROCESSED, DUPLICATE }

    /** Resposta interpretada (o tipo serve para logs e métricas no adapter). */
    public record Result(Outcome outcome, MessageMetadata metadata) {
    }

    private final ProcessedMessageRepositoryPort processedMessages;
    private final SagaReplyHandler handler;
    private final JsonMapper jsonMapper;

    public ReplyDispatcher(ProcessedMessageRepositoryPort processedMessages, SagaReplyHandler handler,
                           JsonMapper jsonMapper) {
        this.processedMessages = processedMessages;
        this.handler = handler;
        // Leitor tolerante (regra do contrato): campos novos e opcionais de outro serviço não quebram o consumo.
        // BigDecimal para decimais: o payload passa por um mapa genérico antes do record, e com double os valores
        // monetários perderiam precisão.
        this.jsonMapper = jsonMapper.rebuild()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .build();
    }

    /**
     * @throws UnreadableMessageException se o corpo não for um envelope válido de uma resposta conhecida
     */
    @Transactional
    public Result dispatch(String body) {
        var envelope = parse(body);
        var replyClass = MessageCatalog.replyClass(envelope.type())
                .orElseThrow(() -> new UnreadableMessageException("Tipo de resposta desconhecido: " + envelope.type()));
        if (envelope.messageId() == null || envelope.sagaId() == null || envelope.payload() == null) {
            throw new UnreadableMessageException("Envelope sem messageId, sagaId ou payload (" + envelope.type() + ")");
        }
        var reply = convert(envelope.payload(), replyClass);
        var metadata = new MessageMetadata(envelope.messageId(), envelope.type(), envelope.sagaId(),
                envelope.correlationId(), envelope.occurredAt());

        if (!processedMessages.registerIfAbsent(envelope.messageId(), envelope.type(), envelope.sagaId())) {
            return new Result(Outcome.DUPLICATE, metadata);
        }
        handler.handle(metadata, reply);
        return new Result(Outcome.PROCESSED, metadata);
    }

    private MessageEnvelope parse(String body) {
        try {
            return jsonMapper.readValue(body, MessageEnvelope.class);
        } catch (JacksonException | IllegalArgumentException e) {
            throw new UnreadableMessageException("Corpo da mensagem não é um envelope JSON válido", e);
        }
    }

    private ReplyPayload convert(Object payload, Class<? extends ReplyPayload> replyClass) {
        try {
            return jsonMapper.convertValue(payload, replyClass);
        } catch (JacksonException | IllegalArgumentException e) {
            throw new UnreadableMessageException("Payload inválido para " + replyClass.getSimpleName(), e);
        }
    }
}
