package br.com.oficina.osservice.shared.observability;

import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Métricas de negócio expostas via Micrometer, para os dashboards de observabilidade exigidos pela Fase 3
 * (volume diário de ordens de serviço, tempo médio de execução por status, erros/falhas de integração). O
 * registro em si (New Relic, via exporter OTLP configurado em {@code application.yml}) é o único pedaço que
 * depende de credenciais externas — as métricas em si são coletadas sempre, mesmo sem nenhum exporter
 * configurado. Ver POST-TECH/FASE-3/plans/05-observabilidade-new-relic.md.
 */
@Component
public class BusinessMetrics {
    private static final String TAG_TYPE = "type";

    private final MeterRegistry registry;

    public BusinessMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void recordServiceOrderCreated() {
        registry.counter("service_order.created").increment();
    }

    /** {@code previousStatus} é o status que a OS acabou de deixar - a duração é quanto tempo ficou nele. */
    public void recordServiceOrderStatusDuration(ServiceOrderStatus previousStatus, Duration duration) {
        Timer.builder("service_order.status.duration")
                .tag("status", previousStatus.name())
                .register(registry)
                .record(duration);
    }

    public void recordIntegrationFailure(String integration) {
        registry.counter("integration.failure", "integration", integration).increment();
    }

    /** Mensagem do outbox entregue à fila/tópico. */
    public void recordOutboxSent(String messageType) {
        registry.counter("messaging.outbox.sent", TAG_TYPE, messageType).increment();
    }

    /** Falha de envio: {@code gaveUp=true} quando a mensagem esgotou as tentativas e virou FAILED (alerta no plano 09). */
    public void recordOutboxFailure(String messageType, boolean gaveUp) {
        registry.counter(gaveUp ? "messaging.outbox.failed" : "messaging.outbox.retry", TAG_TYPE, messageType).increment();
    }

    public void recordSagaStarted() {
        registry.counter("saga.started").increment();
    }

    /** Saga encerrada: {@code outcome} = COMPLETED, COMPENSATED ou FAILED. */
    public void recordSagaFinished(String outcome, Duration duration) {
        registry.counter("saga." + outcome.toLowerCase(java.util.Locale.ROOT)).increment();
        Timer.builder("saga.duration").tag("outcome", outcome).register(registry).record(duration);
    }

    public void recordSagaCompensationStarted(String step) {
        registry.counter("saga.compensation.started", "step", step).increment();
    }

    public void recordSagaTimeout(String step) {
        registry.counter("saga.timeout", "step", step).increment();
    }

    public void recordSagaReplyIgnored(String messageType) {
        registry.counter("saga.reply.ignored", TAG_TYPE, messageType).increment();
    }

    /** Resposta consumida da fila da saga, com o desfecho (processed, duplicate, unreadable, error). */
    public void recordReplyReceived(String messageType, String outcome) {
        registry.counter("messaging.reply.received", TAG_TYPE, messageType, "outcome", outcome).increment();
    }
}
