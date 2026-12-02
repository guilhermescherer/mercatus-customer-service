CREATE TABLE customer (
    id         UUID PRIMARY KEY,
    name       VARCHAR(255) NOT NULL,
    email      VARCHAR(320) NOT NULL,
    phone      VARCHAR(32),
    status     VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version    BIGINT NOT NULL
);

CREATE UNIQUE INDEX uq_customer_email_lower ON customer (LOWER(email));
CREATE INDEX idx_customer_status ON customer (status);

CREATE TABLE address (
    id          UUID PRIMARY KEY,
    customer_id UUID NOT NULL,
    zip_code    VARCHAR(16) NOT NULL,
    street      VARCHAR(255) NOT NULL,
    number      VARCHAR(32) NOT NULL,
    complement  VARCHAR(255),
    district    VARCHAR(255) NOT NULL,
    city        VARCHAR(255) NOT NULL,
    state       VARCHAR(2) NOT NULL,
    country     VARCHAR(2) NOT NULL,
    is_default  BOOLEAN NOT NULL,
    CONSTRAINT fk_address_customer FOREIGN KEY (customer_id) REFERENCES customer (id)
);

CREATE INDEX idx_address_customer ON address (customer_id);

ALTER TABLE address
    ADD CONSTRAINT uq_address_single_default
    EXCLUDE (customer_id WITH =) WHERE (is_default)
    DEFERRABLE INITIALLY DEFERRED;
