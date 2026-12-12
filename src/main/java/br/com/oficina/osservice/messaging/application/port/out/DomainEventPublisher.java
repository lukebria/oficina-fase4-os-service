package br.com.oficina.osservice.messaging.application.port.out;

import br.com.oficina.osservice.messaging.domain.contract.EventPayload;

import java.util.UUID;

/** Publica um evento de domínio no tópico SNS do OS Service, via outbox (exige transação aberta). */
public interface DomainEventPublisher {
    UUID publish(String groupId, EventPayload event);
}
