package br.com.oficina.osservice.messaging.domain.contract;

/** Resposta do Billing: confirma a compensação {@link EstornarPagamento}. */
public record PagamentoEstornado(Long osId, String paymentId) implements ReplyPayload {
}
