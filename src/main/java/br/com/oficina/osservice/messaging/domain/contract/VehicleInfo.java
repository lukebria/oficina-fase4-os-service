package br.com.oficina.osservice.messaging.domain.contract;

/** Dados do veículo enviados no {@link IniciarDiagnostico}. */
public record VehicleInfo(String plate, String brand, String model, Integer year) {
}
