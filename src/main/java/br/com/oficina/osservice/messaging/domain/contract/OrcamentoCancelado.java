package br.com.oficina.osservice.messaging.domain.contract;

/** Resposta do Billing: confirma a compensação {@link CancelarOrcamento}. */
public record OrcamentoCancelado(Long osId, String budgetId) implements ReplyPayload {
}
