package br.com.oficina.osservice.messaging.application.port.out;

import br.com.oficina.osservice.messaging.domain.OutboxMessage;

import java.time.Instant;
import java.util.List;

public interface OutboxRepositoryPort {
    OutboxMessage save(OutboxMessage message);

    /**
     * Trava (sem esperar por linhas já travadas por outra réplica) até {@code limit} mensagens pendentes e vencidas,
     * na ordem de gravação, ignorando as que têm outra pendente mais antiga no mesmo grupo FIFO.
     */
    List<OutboxMessage> lockNextBatch(Instant now, int limit);

    int deleteSentBefore(Instant limit);
}
