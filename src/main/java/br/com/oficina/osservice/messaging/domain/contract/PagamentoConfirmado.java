package br.com.oficina.osservice.messaging.domain.contract;

import java.math.BigDecimal;

/** Resposta do Billing: pagamento aprovado no Mercado Pago. */
public record PagamentoConfirmado(Long osId, String budgetId, String paymentId, BigDecimal amount) implements ReplyPayload {
}
