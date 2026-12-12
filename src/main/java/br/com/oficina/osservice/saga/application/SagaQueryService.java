package br.com.oficina.osservice.saga.application;

import br.com.oficina.osservice.saga.application.port.in.SagaQueryUseCase;
import br.com.oficina.osservice.saga.application.port.out.SagaRepositoryPort;
import br.com.oficina.osservice.serviceorder.application.port.out.ServiceOrderRepositoryPort;
import br.com.oficina.osservice.serviceorder.domain.ServiceOrder;
import br.com.oficina.osservice.shared.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SagaQueryService implements SagaQueryUseCase {
    private final SagaRepositoryPort sagas;
    private final ServiceOrderRepositoryPort serviceOrders;

    public SagaQueryService(SagaRepositoryPort sagas, ServiceOrderRepositoryPort serviceOrders) {
        this.sagas = sagas;
        this.serviceOrders = serviceOrders;
    }

    @Override
    @Transactional(readOnly = true)
    public SagaView findByServiceOrder(Long serviceOrderId) {
        var saga = sagas.findByServiceOrderId(serviceOrderId)
                .orElseThrow(() -> new BusinessException("Saga não encontrada para a OS informada.",
                        HttpStatus.NOT_FOUND));
        var status = serviceOrders.findById(serviceOrderId).map(ServiceOrder::getStatus).orElse(null);
        return new SagaView(saga, status, sagas.history(saga.getId()));
    }
}
