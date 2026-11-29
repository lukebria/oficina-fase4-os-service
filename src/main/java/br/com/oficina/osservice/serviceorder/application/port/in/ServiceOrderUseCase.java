package br.com.oficina.osservice.serviceorder.application.port.in;

import br.com.oficina.osservice.serviceorder.domain.ServiceOrder;

import java.util.List;

/**
 * Casos de uso de atendimento (admin/atendente). As transições entre RECEBIDA e FINALIZADA são conduzidas pelo
 * orquestrador da saga (plano 07), não por endpoints de status; o atendimento só abre a OS e registra a entrega.
 */
public interface ServiceOrderUseCase {
    List<ServiceOrder> list(boolean all);

    ServiceOrder findById(Long id);

    ServiceOrder create(CreateServiceOrderCommand command);

    ServiceOrder deliver(Long id);
}
