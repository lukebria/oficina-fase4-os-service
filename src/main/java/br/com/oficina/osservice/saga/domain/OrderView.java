package br.com.oficina.osservice.saga.domain;

import br.com.oficina.osservice.messaging.domain.contract.CustomerInfo;
import br.com.oficina.osservice.messaging.domain.contract.VehicleInfo;
import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;

/** O que a máquina de estados precisa saber da OS para decidir e montar os comandos. */
public record OrderView(
        Long osId,
        String osCode,
        ServiceOrderStatus status,
        VehicleInfo vehicle,
        CustomerInfo customer,
        String customerNotes
) {
}
