package br.com.oficina.osservice.customer.application.port.in;

import br.com.oficina.osservice.customer.domain.CustomerStatus;

public record CustomerCommand(String name, String document, String email, String phone, CustomerStatus status) {}
