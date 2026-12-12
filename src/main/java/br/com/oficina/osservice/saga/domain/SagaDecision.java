package br.com.oficina.osservice.saga.domain;

import br.com.oficina.osservice.messaging.domain.contract.CommandPayload;

import java.util.List;

/**
 * Resultado de um evento na máquina de estados: mudanças na OS, comandos a enviar (nesta ordem) e entradas da linha
 * do tempo. {@code ignoredReason} preenchido quer dizer que o evento não era esperado e nada mudou.
 */
public record SagaDecision(
        List<OrderUpdate> orderUpdates,
        List<CommandPayload> commands,
        List<SagaHistoryEntry> history,
        String ignoredReason
) {
    public SagaDecision {
        orderUpdates = List.copyOf(orderUpdates);
        commands = List.copyOf(commands);
        history = List.copyOf(history);
    }

    public static SagaDecision none() {
        return new SagaDecision(List.of(), List.of(), List.of(), null);
    }

    public static SagaDecision ignored(String reason) {
        return new SagaDecision(List.of(), List.of(), List.of(), reason);
    }

    public boolean isIgnored() {
        return ignoredReason != null;
    }

    public boolean isEmpty() {
        return orderUpdates.isEmpty() && commands.isEmpty() && history.isEmpty() && ignoredReason == null;
    }
}
