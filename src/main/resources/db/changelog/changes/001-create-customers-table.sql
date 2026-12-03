--liquibase formatted sql

--changeset dev:001-create-customers-table
CREATE TABLE customers
(
    id         BIGSERIAL    NOT NULL,
    email      VARCHAR(255) NOT NULL,
    full_name  VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT pk_customers PRIMARY KEY (id),
    CONSTRAINT uq_customers_email UNIQUE (email)
);

--rollback DROP TABLE customers;
