package br.com.oficina.osservice.messaging.domain.contract;

/** Compensação no Execution: descarta o diagnóstico da OS. */
public record CancelarDiagnostico(Long osId, String reason) implements CommandPayload {
}
