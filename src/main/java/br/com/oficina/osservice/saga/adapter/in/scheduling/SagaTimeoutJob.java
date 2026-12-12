package br.com.oficina.osservice.saga.adapter.in.scheduling;

import br.com.oficina.osservice.saga.application.SagaTimeoutHandler;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Verificador de prazos da saga; como o relay do outbox, só roda com a mensageria ligada. */
@Component
@ConditionalOnProperty(prefix = "app.messaging", name = "enabled", havingValue = "true")
class SagaTimeoutJob {
    private final SagaTimeoutHandler handler;

    SagaTimeoutJob(SagaTimeoutHandler handler) {
        this.handler = handler;
    }

    @Scheduled(fixedDelayString = "${app.saga.timeout-scan-interval-ms:30000}")
    void checkDeadlines() {
        handler.handleOverdue();
    }
}
