package br.com.oficina.osservice.saga.domain;

import java.time.Duration;
import java.time.Instant;

/** Prazos de cada passo (plano 04.4) e quantos reenvios a compensação tem antes de a saga falhar. */
public record SagaTimeouts(
        Duration diagnosis,
        Duration budget,
        Duration approval,
        Duration payment,
        Duration executionStart,
        Duration compensation,
        int maxCompensationRetries
) {
    /** Prazo do passo a partir de {@code now}; {@code null} quando o passo não tem prazo (execução, concluída). */
    public Instant deadlineFor(SagaStep step, Instant now) {
        var duration = switch (step) {
            case AGUARDANDO_DIAGNOSTICO -> diagnosis;
            case AGUARDANDO_ORCAMENTO -> budget;
            case AGUARDANDO_APROVACAO -> approval;
            case AGUARDANDO_PAGAMENTO -> payment;
            case AGUARDANDO_INICIO_EXECUCAO -> executionStart;
            case COMPENSANDO -> compensation;
            case EM_EXECUCAO, CONCLUIDA -> null;
        };
        return duration == null ? null : now.plus(duration);
    }
}
