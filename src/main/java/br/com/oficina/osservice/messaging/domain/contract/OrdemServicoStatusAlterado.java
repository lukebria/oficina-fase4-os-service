package br.com.oficina.osservice.messaging.domain.contract;

import java.time.Instant;

/** Evento de domínio (SNS {@code os-events}): a OS mudou de status. {@code previousStatus} é nulo na abertura. */
public record OrdemServicoStatusAlterado(Long osId, String osCode, String previousStatus, String newStatus, String reason, Instant changedAt) implements EventPayload {
}
