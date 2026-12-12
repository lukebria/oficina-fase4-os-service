package br.com.oficina.osservice.messaging.application.port.in;

import br.com.oficina.osservice.messaging.domain.MessageMetadata;
import br.com.oficina.osservice.messaging.domain.contract.ReplyPayload;

/**
 * Recebe as respostas de Billing e Execution já desserializadas e deduplicadas. Implementado pelo orquestrador da
 * saga (plano 04, passo 4). Roda dentro da transação que registra a mensagem como processada: se lançar exceção,
 * nada é gravado e a mensagem volta para a fila.
 */
public interface SagaReplyHandler {
    void handle(MessageMetadata metadata, ReplyPayload reply);
}
