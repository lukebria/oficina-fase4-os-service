package br.com.oficina.osservice.serviceorder.application.port.in;

/** Abertura da OS: cliente, veículo e o relato do cliente. Serviços e peças são definidos no diagnóstico (Execution). */
public record CreateServiceOrderCommand(
        String customerDocument,
        CustomerData customer,
        VehicleData vehicle,
        String customerNotes
) {
    public record CustomerData(String name, String email, String phone) {}

    public record VehicleData(String plate, String brand, String model, Integer manufacturingYear) {}
}
