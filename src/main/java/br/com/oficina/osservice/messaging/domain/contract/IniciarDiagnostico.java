package br.com.oficina.osservice.messaging.domain.contract;

/** Comando ao Execution: abre o diagnóstico do veículo da OS. */
public record IniciarDiagnostico(Long osId, String osCode, VehicleInfo vehicle, String customerNotes) implements CommandPayload {
}
