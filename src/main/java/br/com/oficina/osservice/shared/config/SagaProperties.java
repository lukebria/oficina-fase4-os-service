package br.com.oficina.osservice.shared.config;

import br.com.oficina.osservice.saga.domain.SagaTimeouts;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Prazos da saga (plano 04.4). Os padrões são os aprovados; para o vídeo, encurtar por variável de ambiente (ex.:
 * {@code SAGA_TIMEOUT_PAYMENT=2m}).
 */
@ConfigurationProperties(prefix = "app.saga")
public record SagaProperties(
        @DefaultValue Timeouts timeouts,
        @DefaultValue("3") int compensationMaxRetries,
        @DefaultValue("30000") long timeoutScanIntervalMs,
        @DefaultValue("50") int timeoutScanBatchSize
) {
    /** Prazo de cada passo. */
    public record Timeouts(
            @DefaultValue("48h") Duration diagnosis,
            @DefaultValue("5m") Duration budget,
            @DefaultValue("7d") Duration approval,
            @DefaultValue("48h") Duration payment,
            @DefaultValue("10m") Duration executionStart,
            @DefaultValue("10m") Duration compensation
    ) {
    }

    public SagaTimeouts toDomain() {
        return new SagaTimeouts(timeouts.diagnosis(), timeouts.budget(), timeouts.approval(), timeouts.payment(),
                timeouts.executionStart(), timeouts.compensation(), compensationMaxRetries);
    }
}
