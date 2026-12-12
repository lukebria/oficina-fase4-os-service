package br.com.oficina.osservice.messaging.application.port.out;

import br.com.oficina.osservice.messaging.domain.contract.CommandPayload;

import java.util.UUID;

/**
 * Envia um comando da saga. A mensagem é gravada no outbox e só sai depois do commit, por isso exige uma transação
 * aberta pelo chamador. O {@code sagaId} é o {@code MessageGroupId} da fila FIFO de destino.
 */
public interface SagaCommandPublisher {
    UUID send(UUID sagaId, String correlationId, CommandPayload command);
}
