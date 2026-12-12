-- Orquestrador da saga (plano 04.4): uma saga por OS, com máquina de estados persistida e linha do tempo.

CREATE TABLE saga_instance (
    id UUID PRIMARY KEY,
    service_order_id BIGINT NOT NULL UNIQUE REFERENCES service_orders(id),
    state VARCHAR(20) NOT NULL,
    current_step VARCHAR(40) NOT NULL,
    deadline_at TIMESTAMPTZ,
    correlation_id VARCHAR(64),
    budget_id VARCHAR(64),
    payment_id VARCHAR(64),
    pending_compensations VARCHAR(255),
    compensation_attempts INTEGER NOT NULL DEFAULT 0,
    failure_reason TEXT,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    finished_at TIMESTAMPTZ,
    CONSTRAINT saga_instance_state_chk CHECK (state IN ('RUNNING', 'COMPENSATING', 'COMPLETED', 'COMPENSATED',
        'FAILED')),
    CONSTRAINT saga_instance_step_chk CHECK (current_step IN ('AGUARDANDO_DIAGNOSTICO', 'AGUARDANDO_ORCAMENTO',
        'AGUARDANDO_APROVACAO', 'AGUARDANDO_PAGAMENTO', 'AGUARDANDO_INICIO_EXECUCAO', 'EM_EXECUCAO', 'CONCLUIDA',
        'COMPENSANDO'))
);
-- Verificador de prazos: sagas em andamento ou compensando com prazo vencido.
CREATE INDEX idx_saga_instance_deadline ON saga_instance(state, deadline_at);

CREATE TABLE saga_step_history (
    id BIGSERIAL PRIMARY KEY,
    saga_id UUID NOT NULL REFERENCES saga_instance(id) ON DELETE CASCADE,
    kind VARCHAR(20) NOT NULL,
    message_type VARCHAR(60),
    detail TEXT,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT saga_step_history_kind_chk CHECK (kind IN ('COMMAND_SENT', 'REPLY_RECEIVED', 'REPLY_IGNORED', 'TIMEOUT',
        'STATE_CHANGED'))
);
CREATE INDEX idx_saga_step_history_saga ON saga_step_history(saga_id, id);
