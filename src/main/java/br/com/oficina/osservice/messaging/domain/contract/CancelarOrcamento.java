package br.com.oficina.osservice.messaging.domain.contract;

/** Compensação no Billing: cancela o orçamento da OS. */
public record CancelarOrcamento(Long osId, String budgetId, String reason) implements CommandPayload {
}
