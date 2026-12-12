package br.com.oficina.osservice.messaging.application;

import br.com.oficina.osservice.messaging.application.port.out.OutboxRepositoryPort;
import br.com.oficina.osservice.messaging.application.port.out.ProcessedMessageRepositoryPort;
import br.com.oficina.osservice.shared.config.MessagingProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;

/** Limpeza das tabelas da mensageria: mensagens já enviadas e ids já processados mais antigos que a retenção. */
@Service
public class MessagingHousekeeping {
    private static final Logger LOG = LoggerFactory.getLogger(MessagingHousekeeping.class);

    private final OutboxRepositoryPort outbox;
    private final ProcessedMessageRepositoryPort processedMessages;
    private final MessagingProperties properties;
    private final Clock clock;

    public MessagingHousekeeping(OutboxRepositoryPort outbox, ProcessedMessageRepositoryPort processedMessages,
                                 MessagingProperties properties, Clock clock) {
        this.outbox = outbox;
        this.processedMessages = processedMessages;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public void purge() {
        var now = clock.instant();
        var sent = outbox.deleteSentBefore(now.minus(Duration.ofDays(properties.retention().sentOutboxDays())));
        var processed = processedMessages.deleteProcessedBefore(
                now.minus(Duration.ofDays(properties.retention().processedMessageDays())));
        LOG.info("Limpeza da mensageria: {} mensagens enviadas e {} ids processados removidos", sent, processed);
    }
}
