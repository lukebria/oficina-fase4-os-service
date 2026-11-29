package br.com.oficina.osservice.customer.adapter.in.web;

import br.com.oficina.osservice.customer.application.port.in.CustomerCommand;
import br.com.oficina.osservice.customer.domain.CustomerStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CustomerRequestDto(
        @NotBlank @Size(min = 2) String name,
        @NotBlank @Size(min = 11, max = 18) String document,
        @Email String email,
        @Size(min = 8) String phone,
        CustomerStatus status
) {
    public CustomerCommand toCommand() {
        return new CustomerCommand(name(), document(), email(), phone(), status());
    }
}
