package br.com.oficina.osservice.serviceorder.application.port.in;

import br.com.oficina.osservice.serviceorder.domain.ServiceOrder;

/** Consulta do cliente (JWT emitido pela Lambda). A aprovação do orçamento passou para o Billing Service. */
public interface PublicServiceOrderUseCase {
    ServiceOrder findByCode(String code, String document);
}
