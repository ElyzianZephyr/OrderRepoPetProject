--liquibase formatted sql

--changeset dev:002-create-orders-table
CREATE TABLE orders (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    external_id VARCHAR(64) NOT NULL,
    customer_id BIGINT         NOT NULL,
    amount      NUMERIC(19, 2) NOT NULL,
    currency    VARCHAR(3)     NOT NULL,
    status      VARCHAR(20)    NOT NULL DEFAULT 'NEW',
    created_at  TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ    NOT NULL DEFAULT NOW(),

    CONSTRAINT pk_orders PRIMARY KEY (id),
    CONSTRAINT uq_orders_external_id UNIQUE (external_id),
    CONSTRAINT fk_orders_customer FOREIGN KEY (customer_id)
        REFERENCES customers (id) ON DELETE RESTRICT,
    CONSTRAINT chk_orders_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_orders_currency CHECK (currency IN ('USD', 'EUR', 'RUB')),
    CONSTRAINT chk_orders_status CHECK (status IN ('NEW', 'PAID', 'CANCELLED'))
);

--rollback DROP TABLE orders;
