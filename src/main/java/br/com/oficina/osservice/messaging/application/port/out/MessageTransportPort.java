package br.com.oficina.osservice.messaging.application.port.out;

import br.com.oficina.osservice.messaging.domain.OutboxMessage;

/** Envio físico de uma mensagem do outbox para a fila SQS ou o tópico SNS FIFO do destino. */
public interface MessageTransportPort {
    void send(OutboxMessage message);
}
