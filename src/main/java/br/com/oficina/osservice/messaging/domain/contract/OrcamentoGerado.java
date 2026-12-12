package br.com.oficina.osservice.messaging.domain.contract;

import java.math.BigDecimal;

/** Resposta do Billing: orçamento criado e aguardando a aprovação do cliente. */
public record OrcamentoGerado(Long osId, String budgetId, BigDecimal total) implements ReplyPayload {
}
