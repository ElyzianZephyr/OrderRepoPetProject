--liquibase formatted sql

--changeset dev:003-create-orders-indexes
CREATE INDEX idx_orders_customer_id
    ON orders(customer_id);

CREATE INDEX idx_orders_status_created_at
    ON orders(status, created_at DESC);

--rollback DROP INDEX idx_orders_status_created_at;
--rollback DROP INDEX idx_orders_customer_id;
