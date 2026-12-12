package br.com.oficina.osservice.messaging.domain.contract;

/** Comando ao Execution: reserva as peças e executa o serviço do orçamento pago. */
public record ExecutarServico(Long osId, String budgetId) implements CommandPayload {
}
