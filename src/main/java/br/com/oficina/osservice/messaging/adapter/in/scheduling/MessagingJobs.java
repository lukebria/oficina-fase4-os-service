package br.com.oficina.osservice.messaging.adapter.in.scheduling;

import br.com.oficina.osservice.messaging.application.MessagingHousekeeping;
import br.com.oficina.osservice.messaging.application.OutboxRelay;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Agendamentos da mensageria (só com {@code app.messaging.enabled=true}): relay do outbox e limpeza diária. */
@Component
@ConditionalOnProperty(prefix = "app.messaging", name = "enabled", havingValue = "true")
class MessagingJobs {
    private final OutboxRelay relay;
    private final MessagingHousekeeping housekeeping;

    MessagingJobs(OutboxRelay relay, MessagingHousekeeping housekeeping) {
        this.relay = relay;
        this.housekeeping = housekeeping;
    }

    @Scheduled(fixedDelayString = "${app.messaging.outbox.poll-interval-ms:1000}")
    void relayOutbox() {
        relay.relayBatch();
    }

    @Scheduled(cron = "0 30 3 * * *", zone = "UTC")
    void purge() {
        housekeeping.purge();
    }
}
