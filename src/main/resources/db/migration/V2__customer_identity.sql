ALTER TABLE customer ADD COLUMN identity_subject VARCHAR(255);

CREATE UNIQUE INDEX uq_customer_identity_subject ON customer (identity_subject)
    WHERE identity_subject IS NOT NULL;
