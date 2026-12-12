package br.com.oficina.osservice.messaging.domain;

/** Situação de uma mensagem do outbox. */
public enum OutboxStatus {
    PENDING,
    SENT,
    FAILED
}
