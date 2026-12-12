package br.com.oficina.osservice.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Mensageria SQS/SNS FIFO (plano 04.3). Com {@code enabled=false} (padrão) o outbox continua gravando, mas nenhum
 * cliente AWS é criado e o relay e o listener não sobem: testes e execução local não precisam de AWS.
 */
@ConfigurationProperties(prefix = "app.messaging")
public record MessagingProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("homolog") String env,
        @DefaultValue("us-east-1") String region,
        String endpointOverride,
        String eventsTopicArn,
        @DefaultValue Outbox outbox,
        @DefaultValue Replies replies,
        @DefaultValue Retention retention
) {
    /** Relay do outbox: intervalo entre ciclos, tamanho do lote e tentativas antes de desistir. */
    public record Outbox(
            @DefaultValue("1000") long pollIntervalMs,
            @DefaultValue("50") int batchSize,
            @DefaultValue("10") int maxAttempts
    ) {
    }

    /** Long polling da fila de respostas. */
    public record Replies(
            @DefaultValue("20") int waitTimeSeconds,
            @DefaultValue("10") int maxMessages,
            @DefaultValue("5000") long errorBackoffMs
    ) {
    }

    /** Limpeza diária: mensagens enviadas e ids já processados mais antigos que isso são apagados. */
    public record Retention(
            @DefaultValue("7") int sentOutboxDays,
            @DefaultValue("14") int processedMessageDays
    ) {
    }
}
