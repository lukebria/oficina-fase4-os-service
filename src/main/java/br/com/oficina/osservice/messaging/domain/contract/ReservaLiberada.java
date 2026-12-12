package br.com.oficina.osservice.messaging.domain.contract;

/** Resposta do Execution: confirma a compensação {@link LiberarReserva}. */
public record ReservaLiberada(Long osId) implements ReplyPayload {
}
