package br.com.oficina.osservice.messaging.domain.contract;

/** Resposta do Billing: pagamento recusado ou expirado. */
public record PagamentoRecusado(Long osId, String budgetId, PaymentFailureReason reason) implements ReplyPayload {
}
