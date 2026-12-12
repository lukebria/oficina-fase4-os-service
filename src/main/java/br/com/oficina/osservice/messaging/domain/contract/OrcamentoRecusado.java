package br.com.oficina.osservice.messaging.domain.contract;

/** Resposta do Billing: cliente recusou o orçamento. */
public record OrcamentoRecusado(Long osId, String budgetId, String reason) implements ReplyPayload {
}
