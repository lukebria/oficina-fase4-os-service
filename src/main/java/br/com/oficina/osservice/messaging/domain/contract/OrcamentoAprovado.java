package br.com.oficina.osservice.messaging.domain.contract;

import java.time.Instant;

/** Resposta do Billing: cliente aprovou o orçamento. */
public record OrcamentoAprovado(Long osId, String budgetId, Instant approvedAt) implements ReplyPayload {
}
