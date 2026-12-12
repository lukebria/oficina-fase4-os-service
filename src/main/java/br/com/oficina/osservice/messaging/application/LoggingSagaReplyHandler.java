package br.com.oficina.osservice.messaging.application;

import br.com.oficina.osservice.messaging.application.port.in.SagaReplyHandler;
import br.com.oficina.osservice.messaging.domain.MessageMetadata;
import br.com.oficina.osservice.messaging.domain.contract.ReplyPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Implementação provisória do {@link SagaReplyHandler} (plano 04, passo 3): só registra a resposta. Será removida
 * quando o orquestrador da saga (passo 4) implementar a porta.
 */
@Component
public class LoggingSagaReplyHandler implements SagaReplyHandler {
    private static final Logger LOG = LoggerFactory.getLogger(LoggingSagaReplyHandler.class);

    @Override
    public void handle(MessageMetadata metadata, ReplyPayload reply) {
        LOG.info("Resposta da saga recebida (orquestrador ainda não implementado): type={} sagaId={} messageId={}",
                metadata.type(), metadata.sagaId(), metadata.messageId());
    }
}
