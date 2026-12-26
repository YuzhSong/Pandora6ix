ALTER TABLE crm_customer_entitlement ADD COLUMN enabled BOOLEAN NOT NULL DEFAULT TRUE;
CREATE TABLE crm_customer_contact_plan (
 id VARCHAR(36) PRIMARY KEY, enterprise_id VARCHAR(36) NOT NULL, customer_id VARCHAR(36) NOT NULL,
 due_at TIMESTAMP WITH TIME ZONE NOT NULL, instruction VARCHAR(2000) NOT NULL,
 executor_user_id VARCHAR(36) NOT NULL, executor_name VARCHAR(128) NOT NULL,
 status VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','COMPLETED','CANCELLED')),
 source_followup_id VARCHAR(36), completed_followup_id VARCHAR(36), recorder_user_id VARCHAR(36) NOT NULL,
 version BIGINT NOT NULL DEFAULT 0, created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY (enterprise_id,customer_id) REFERENCES crm_customer(enterprise_id,id),
 UNIQUE(enterprise_id,source_followup_id)
);
CREATE INDEX ix_crm_contact_due ON crm_customer_contact_plan(enterprise_id,customer_id,status,due_at,id);
CREATE TABLE crm_customer_order_index (
 id VARCHAR(80) PRIMARY KEY, enterprise_id VARCHAR(36) NOT NULL, customer_id VARCHAR(36) NOT NULL,
 record_id VARCHAR(8) NOT NULL, occurred_at TIMESTAMP WITH TIME ZONE,
 title VARCHAR(4000), order_number VARCHAR(4000), created_at TIMESTAMP WITH TIME ZONE NOT NULL,
 FOREIGN KEY (enterprise_id,customer_id) REFERENCES crm_customer(enterprise_id,id)
);
CREATE INDEX ix_crm_order_history ON crm_customer_order_index(enterprise_id,occurred_at,id);
CREATE TABLE crm_customer_index_version (
 enterprise_id VARCHAR(36) NOT NULL, customer_id VARCHAR(36) NOT NULL, version BIGINT NOT NULL,
 PRIMARY KEY(enterprise_id,customer_id), FOREIGN KEY(enterprise_id,customer_id) REFERENCES crm_customer(enterprise_id,id)
);
