package br.com.oficina.osservice.saga.domain;

import java.time.Instant;

/** Um evento da linha do tempo da saga (endpoint de demonstração e depuração). */
public record SagaHistoryEntry(Kind kind, String messageType, String detail, Instant occurredAt) {

    /** Tipo do evento. */
    public enum Kind {
        COMMAND_SENT,
        REPLY_RECEIVED,
        REPLY_IGNORED,
        TIMEOUT,
        STATE_CHANGED
    }
}
