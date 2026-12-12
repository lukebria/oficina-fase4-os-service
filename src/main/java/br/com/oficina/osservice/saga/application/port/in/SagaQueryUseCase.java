package br.com.oficina.osservice.saga.application.port.in;

import br.com.oficina.osservice.saga.domain.SagaHistoryEntry;
import br.com.oficina.osservice.saga.domain.SagaInstance;
import br.com.oficina.osservice.shared.domain.ServiceOrderStatus;

import java.util.List;

/** Consulta da saga de uma OS (endpoint de demonstração). */
public interface SagaQueryUseCase {

    /** Saga, status atual da OS e linha do tempo. */
    record SagaView(SagaInstance saga, ServiceOrderStatus orderStatus, List<SagaHistoryEntry> history) {
        public SagaView {
            history = List.copyOf(history);
        }
    }

    SagaView findByServiceOrder(Long serviceOrderId);
}
