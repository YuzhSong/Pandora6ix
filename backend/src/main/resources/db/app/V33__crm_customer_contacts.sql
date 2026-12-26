CREATE TABLE crm_customer_contact (
    id VARCHAR(36) PRIMARY KEY,
    enterprise_id VARCHAR(36) NOT NULL,
    customer_id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    granted_fields VARCHAR(4000),
    service_instruction VARCHAR(2000),
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_crm_customer_contact UNIQUE (enterprise_id, customer_id, user_id),
    FOREIGN KEY (enterprise_id, customer_id) REFERENCES crm_customer(enterprise_id, id),
    FOREIGN KEY (enterprise_id, user_id) REFERENCES app_user(enterprise_id, id)
);

CREATE INDEX ix_crm_customer_contact_customer ON crm_customer_contact(enterprise_id, customer_id);
CREATE INDEX ix_crm_customer_contact_user ON crm_customer_contact(enterprise_id, user_id, expires_at);
CREATE INDEX ix_crm_customer_contact_expiry ON crm_customer_contact(enterprise_id, expires_at);

-- Mirror existing single-owner assignments into the new contact table so authority is preserved.
INSERT INTO crm_customer_contact(id, enterprise_id, customer_id, user_id, granted_fields, service_instruction, expires_at, version)
SELECT CAST(RANDOM_UUID() AS VARCHAR(36)), enterprise_id, id, owner_user_id, granted_fields, service_instruction, owner_expires_at, 0
FROM crm_customer
WHERE owner_user_id IS NOT NULL AND owner_expires_at IS NOT NULL AND owner_expires_at > CURRENT_TIMESTAMP;

-- Specific source description for source=OTHER.
ALTER TABLE crm_customer ADD COLUMN source_detail VARCHAR(256);
