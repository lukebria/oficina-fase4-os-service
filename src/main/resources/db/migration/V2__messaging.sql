-- Mensageria do OS Service (plano 04.3): transactional outbox e idempotência do consumidor.

-- Mensagens a enviar, gravadas na mesma transação da mudança de estado. O relay envia a mais antiga pendente de cada
-- grupo FIFO (message_group_id = sagaId nos comandos, os-<id> nos eventos); id crescente define a ordem.
CREATE TABLE outbox (
    id BIGSERIAL PRIMARY KEY,
    message_id UUID NOT NULL UNIQUE,
    destination VARCHAR(40) NOT NULL,
    message_type VARCHAR(60) NOT NULL,
    saga_id UUID,
    message_group_id VARCHAR(128) NOT NULL,
    correlation_id VARCHAR(64),
    traceparent VARCHAR(64),
    payload TEXT NOT NULL,
    status VARCHAR(10) NOT NULL DEFAULT 'PENDING',
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sent_at TIMESTAMPTZ,
    CONSTRAINT outbox_status_chk CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    CONSTRAINT outbox_destination_chk CHECK (destination IN ('EXECUTION_COMMANDS', 'BILLING_COMMANDS',
        'OS_SAGA_REPLIES', 'OS_EVENTS'))
);
CREATE INDEX idx_outbox_pending ON outbox(status, next_attempt_at);
CREATE INDEX idx_outbox_group ON outbox(message_group_id, status, id);

-- Respostas já consumidas (messageId do envelope): uma resposta repetida é descartada sem efeito.
CREATE TABLE processed_message (
    message_id UUID PRIMARY KEY,
    message_type VARCHAR(60) NOT NULL,
    saga_id UUID,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_processed_message_processed_at ON processed_message(processed_at);
