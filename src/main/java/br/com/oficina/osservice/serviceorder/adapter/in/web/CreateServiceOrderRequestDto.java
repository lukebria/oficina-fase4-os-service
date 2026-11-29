package br.com.oficina.osservice.serviceorder.adapter.in.web;

import br.com.oficina.osservice.serviceorder.application.port.in.CreateServiceOrderCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateServiceOrderRequestDto(
        @NotBlank @Size(min = 11, max = 18) String customerDocument,
        @Valid @NotNull CustomerData customer,
        @Valid @NotNull VehicleData vehicle,
        String customerNotes
) {
    public record CustomerData(
            @NotBlank @Size(min = 2) String name,
            @Email String email,
            @Size(min = 8) String phone
    ) {}

    public record VehicleData(
            @NotBlank @Size(min = 7, max = 8) String plate,
            @NotBlank @Size(min = 2) String brand,
            @NotBlank String model,
            @NotNull @Min(1900) Integer manufacturingYear
    ) {}

    public CreateServiceOrderCommand toCommand() {
        return new CreateServiceOrderCommand(
                customerDocument(),
                new CreateServiceOrderCommand.CustomerData(customer().name(), customer().email(), customer().phone()),
                new CreateServiceOrderCommand.VehicleData(vehicle().plate(), vehicle().brand(), vehicle().model(), vehicle().manufacturingYear()),
                customerNotes()
        );
    }
}
