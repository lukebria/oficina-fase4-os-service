package br.com.oficina.osservice.saga.application.port.in;

import br.com.oficina.osservice.serviceorder.domain.ServiceOrder;

import java.util.UUID;

/** Inicia a saga de uma OS recém-aberta, na transação da abertura. */
public interface StartSagaUseCase {
    UUID start(ServiceOrder order);
}
