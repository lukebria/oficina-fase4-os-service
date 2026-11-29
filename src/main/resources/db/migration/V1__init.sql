-- OS Service (Fase 4): schema próprio. Catálogo, peças e itens da OS foram para o Execution Service; valores e
-- aprovação do orçamento, para o Billing Service. A OS guarda só um resumo do orçamento e do pagamento, recebido
-- por mensagem (sem acessar o banco de outro serviço).

CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(30) NOT NULL DEFAULT 'ATTENDANT',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT users_role_chk CHECK (role IN ('ADMIN', 'ATTENDANT', 'MECHANIC'))
);

CREATE TABLE customers (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    document VARCHAR(18) NOT NULL UNIQUE,
    email VARCHAR(255),
    phone VARCHAR(30),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT customers_status_chk CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE TABLE vehicles (
    id BIGSERIAL PRIMARY KEY,
    customer_id BIGINT NOT NULL REFERENCES customers(id) ON DELETE CASCADE,
    plate VARCHAR(8) NOT NULL UNIQUE,
    brand VARCHAR(120) NOT NULL,
    model VARCHAR(120) NOT NULL,
    manufacturing_year INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_vehicles_customer_id ON vehicles(customer_id);

CREATE TABLE service_orders (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(40) NOT NULL UNIQUE,
    customer_id BIGINT NOT NULL REFERENCES customers(id),
    vehicle_id BIGINT NOT NULL REFERENCES vehicles(id),
    status VARCHAR(40) NOT NULL DEFAULT 'RECEBIDA',
    customer_notes TEXT,
    -- Resumo vindo das respostas da saga (Execution: diagnóstico; Billing: orçamento e pagamento)
    diagnosis TEXT,
    budget_id VARCHAR(64),
    budget_total NUMERIC(12, 2),
    payment_status VARCHAR(30),
    status_reason TEXT,
    approved_at TIMESTAMPTZ,
    started_at TIMESTAMPTZ,
    finalized_at TIMESTAMPTZ,
    delivered_at TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT service_orders_status_chk CHECK (status IN ('RECEBIDA', 'EM_DIAGNOSTICO', 'AGUARDANDO_APROVACAO',
        'AGUARDANDO_PAGAMENTO', 'EM_EXECUCAO', 'FINALIZADA', 'ENTREGUE', 'RECUSADA', 'CANCELADA'))
);
CREATE INDEX idx_service_orders_customer_id ON service_orders(customer_id);
CREATE INDEX idx_service_orders_vehicle_id ON service_orders(vehicle_id);
CREATE INDEX idx_service_orders_status ON service_orders(status);

CREATE TABLE service_order_status_history (
    id BIGSERIAL PRIMARY KEY,
    service_order_id BIGINT NOT NULL REFERENCES service_orders(id) ON DELETE CASCADE,
    status VARCHAR(40) NOT NULL,
    comment TEXT,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT service_order_status_history_status_chk CHECK (status IN ('RECEBIDA', 'EM_DIAGNOSTICO',
        'AGUARDANDO_APROVACAO', 'AGUARDANDO_PAGAMENTO', 'EM_EXECUCAO', 'FINALIZADA', 'ENTREGUE', 'RECUSADA', 'CANCELADA'))
);
CREATE INDEX idx_service_order_status_history_order_id ON service_order_status_history(service_order_id);
