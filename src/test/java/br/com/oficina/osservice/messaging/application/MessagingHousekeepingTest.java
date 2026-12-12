package br.com.oficina.osservice.messaging.application;

import br.com.oficina.osservice.messaging.application.port.out.OutboxRepositoryPort;
import br.com.oficina.osservice.messaging.application.port.out.ProcessedMessageRepositoryPort;
import br.com.oficina.osservice.shared.config.MessagingProperties;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class MessagingHousekeepingTest {
    private static final Instant NOW = Instant.parse("2026-12-12T03:30:00Z");

    @Test
    void purgeShouldDeleteOnlyRowsOlderThanRetention() {
        var outbox = mock(OutboxRepositoryPort.class);
        var processed = mock(ProcessedMessageRepositoryPort.class);
        var properties = new MessagingProperties(false, "homolog", "us-east-1", null, null,
                new MessagingProperties.Outbox(1000, 50, 10), new MessagingProperties.Replies(20, 10, 5000),
                new MessagingProperties.Retention(7, 14));

        new MessagingHousekeeping(outbox, processed, properties, Clock.fixed(NOW, ZoneOffset.UTC)).purge();

        verify(outbox).deleteSentBefore(Instant.parse("2026-12-05T03:30:00Z"));
        verify(processed).deleteProcessedBefore(Instant.parse("2026-11-28T03:30:00Z"));
    }
}
