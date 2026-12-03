ALTER TABLE crm_customer ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE crm_customer ADD CONSTRAINT uq_crm_customer_enterprise_id UNIQUE (enterprise_id, id);

CREATE TABLE crm_customer_activity (
    id VARCHAR(36) PRIMARY KEY,
    enterprise_id VARCHAR(36) NOT NULL,
    customer_id VARCHAR(36) NOT NULL,
    activity_type VARCHAR(16) NOT NULL CHECK (activity_type IN ('VISIT', 'SALON', 'SERVICE', 'OTHER')),
    title VARCHAR(128) NOT NULL,
    occurred_on DATE NOT NULL,
    note VARCHAR(2000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (enterprise_id, customer_id) REFERENCES crm_customer(enterprise_id, id)
);
CREATE INDEX ix_crm_customer_activity_page ON crm_customer_activity(enterprise_id, customer_id, occurred_on, id);

CREATE TABLE crm_customer_entitlement (
    id VARCHAR(36) PRIMARY KEY,
    enterprise_id VARCHAR(36) NOT NULL,
    customer_id VARCHAR(36) NOT NULL,
    kind VARCHAR(16) NOT NULL CHECK (kind IN ('BENEFIT', 'SERVICE')),
    title VARCHAR(128) NOT NULL,
    note VARCHAR(2000),
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'COMPLETED')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMP WITH TIME ZONE,
    version BIGINT NOT NULL DEFAULT 0,
    FOREIGN KEY (enterprise_id, customer_id) REFERENCES crm_customer(enterprise_id, id),
    CHECK ((status = 'COMPLETED') = (completed_at IS NOT NULL))
);
CREATE INDEX ix_crm_customer_entitlement_page ON crm_customer_entitlement(enterprise_id, customer_id, created_at, id);
