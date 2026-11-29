package br.com.oficina.osservice.vehicle.application.port.in;

import br.com.oficina.osservice.vehicle.domain.Vehicle;

import java.util.List;

public interface VehicleUseCase {
    List<Vehicle> list();

    Vehicle findById(Long id);

    Vehicle create(VehicleCommand command);

    Vehicle update(Long id, VehicleCommand command);

    void delete(Long id);
}
