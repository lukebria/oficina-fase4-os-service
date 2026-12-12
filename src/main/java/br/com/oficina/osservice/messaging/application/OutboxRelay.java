package br.com.oficina.osservice.messaging.application;

import br.com.oficina.osservice.messaging.application.port.out.MessageTransportPort;
import br.com.oficina.osservice.messaging.application.port.out.OutboxRepositoryPort;
import br.com.oficina.osservice.messaging.domain.OutboxMessage;
import br.com.oficina.osservice.messaging.domain.OutboxStatus;
import br.com.oficina.osservice.shared.config.MessagingProperties;
import br.com.oficina.osservice.shared.observability.BusinessMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/**
 * Envia as mensagens pendentes do outbox. Cada ciclo trava um lote (outras réplicas pulam as linhas travadas) com
 * no máximo uma mensagem por grupo FIFO, a mais antiga, então a ordem por saga é preservada mesmo com backoff.
 * Entrega pelo menos uma vez: se o commit falhar depois do envio, a mensagem sai de novo com o mesmo
 * {@code MessageDeduplicationId} e o consumidor a descarta.
 */
@Service
@ConditionalOnProperty(prefix = "app.messaging", name = "enabled", havingValue = "true")
public class OutboxRelay {
    private static final Logger LOG = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepositoryPort outbox;
    private final MessageTransportPort transport;
    private final MessagingProperties properties;
    private final BusinessMetrics metrics;
    private final Clock clock;

    public OutboxRelay(OutboxRepositoryPort outbox, MessageTransportPort transport, MessagingProperties properties,
                       BusinessMetrics metrics, Clock clock) {
        this.outbox = outbox;
        this.transport = transport;
        this.properties = properties;
        this.metrics = metrics;
        this.clock = clock;
    }

    /** Um ciclo do relay; devolve quantas mensagens foram enviadas. */
    @Transactional
    public int relayBatch() {
        var batch = outbox.lockNextBatch(clock.instant(), properties.outbox().batchSize());
        var sent = 0;
        for (var message : batch) {
            if (relay(message)) {
                sent++;
            }
            outbox.save(message);
        }
        return sent;
    }

    @SuppressWarnings("PMD.AvoidCatchingGenericException") // qualquer falha do SDK vira nova tentativa
    private boolean relay(OutboxMessage message) {
        try {
            transport.send(message);
            message.markSent(clock.instant());
            metrics.recordOutboxSent(message.getMessageType());
            return true;
        } catch (RuntimeException e) {
            message.registerFailure(e.getClass().getSimpleName() + ": " + e.getMessage(), clock.instant(),
                    properties.outbox().maxAttempts());
            var gaveUp = message.getStatus() == OutboxStatus.FAILED;
            metrics.recordOutboxFailure(message.getMessageType(), gaveUp);
            if (gaveUp) {
                LOG.error("Outbox: mensagem {} ({}) desistida após {} tentativas: {}", message.getMessageId(),
                        message.getMessageType(), message.getAttempts(), message.getLastError());
            } else {
                LOG.warn("Outbox: falha ao enviar {} ({}), tentativa {}; nova tentativa em {}", message.getMessageId(),
                        message.getMessageType(), message.getAttempts(), message.getNextAttemptAt());
            }
            return false;
        }
    }
}
