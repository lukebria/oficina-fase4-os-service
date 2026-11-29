package br.com.oficina.osservice.vehicle.application.port.in;

public record VehicleCommand(Long customerId, String plate, String brand, String model, Integer manufacturingYear) {}
