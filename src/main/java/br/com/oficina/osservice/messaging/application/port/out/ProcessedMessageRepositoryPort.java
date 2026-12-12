package br.com.oficina.osservice.messaging.application.port.out;

import java.time.Instant;
import java.util.UUID;

public interface ProcessedMessageRepositoryPort {
    /** Registra a mensagem como processada; devolve {@code false} se ela já tinha sido processada antes. */
    boolean registerIfAbsent(UUID messageId, String messageType, UUID sagaId);

    int deleteProcessedBefore(Instant limit);
}
