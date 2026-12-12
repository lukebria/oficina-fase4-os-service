package br.com.oficina.osservice.messaging.domain.contract;

/** Compensação no Billing: estorna o pagamento (refund no Mercado Pago). */
public record EstornarPagamento(Long osId, String budgetId, String paymentId, String reason) implements CommandPayload {
}
