package br.com.oficina.osservice.serviceorder.adapter.in.web;

import br.com.oficina.osservice.serviceorder.domain.ServiceOrder;
import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;

import java.util.List;

public record PublicServiceOrderResponseDto(
        String code,
        ServiceOrderStatus status,
        String customerName,
        VehicleView vehicle,
        String diagnosis,
        ServiceOrderResponseDto.BudgetView budget,
        List<ServiceOrderResponseDto.HistoryView> history
) {
    public static PublicServiceOrderResponseDto from(ServiceOrder order) {
        return new PublicServiceOrderResponseDto(
                order.getCode(),
                order.getStatus(),
                order.getCustomer().getName(),
                new VehicleView(order.getVehicle().getPlate(), order.getVehicle().getBrand(), order.getVehicle().getModel(),
                        order.getVehicle().getManufacturingYear()),
                order.getDiagnosis(),
                ServiceOrderResponseDto.BudgetView.from(order),
                ServiceOrderResponseDto.historyOf(order)
        );
    }

    public record VehicleView(String plate, String brand, String model, Integer manufacturingYear) {}
}
