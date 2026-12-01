CREATE TABLE crm_customer (
    id VARCHAR(36) PRIMARY KEY,
    enterprise_id VARCHAR(36) NOT NULL REFERENCES enterprise(id),
    name VARCHAR(128) NOT NULL,
    customer_type VARCHAR(16) NOT NULL CHECK (customer_type IN ('PERSONAL', 'ENTERPRISE')),
    source VARCHAR(16) NOT NULL CHECK (source IN ('MALL', 'TICKETING', 'OFFLINE', 'OTHER')),
    source_customer_id VARCHAR(128) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_crm_customer_source UNIQUE (enterprise_id, source, source_customer_id)
);

CREATE INDEX ix_crm_customer_page ON crm_customer(enterprise_id, created_at, id);
