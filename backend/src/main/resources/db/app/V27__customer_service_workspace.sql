ALTER TABLE crm_customer_activity ADD COLUMN executor_user_id VARCHAR(36);
ALTER TABLE crm_customer_activity ADD COLUMN executor_name VARCHAR(128);
ALTER TABLE crm_customer_activity ADD COLUMN recorder_user_id VARCHAR(36);
CREATE TABLE crm_customer_followup (
 id VARCHAR(36) PRIMARY KEY, enterprise_id VARCHAR(36) NOT NULL, customer_id VARCHAR(36) NOT NULL,
 request_id VARCHAR(36) NOT NULL, fingerprint VARCHAR(64) NOT NULL,
 occurred_at TIMESTAMP WITH TIME ZONE NOT NULL, method VARCHAR(16) NOT NULL,
 content VARCHAR(2000) NOT NULL, feedback VARCHAR(2000), outcome VARCHAR(2000),
 next_contact_at TIMESTAMP WITH TIME ZONE, activity_id VARCHAR(36),
 executor_user_id VARCHAR(36) NOT NULL, executor_name VARCHAR(128) NOT NULL, recorder_user_id VARCHAR(36) NOT NULL,
 created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY (enterprise_id, customer_id) REFERENCES crm_customer(enterprise_id,id),
 UNIQUE(enterprise_id,customer_id,request_id)
);
CREATE INDEX ix_crm_followup_history ON crm_customer_followup(enterprise_id,customer_id,occurred_at,id);
CREATE TABLE crm_customer_service_use (
 id VARCHAR(36) PRIMARY KEY, enterprise_id VARCHAR(36) NOT NULL, customer_id VARCHAR(36) NOT NULL,
 entitlement_id VARCHAR(36) NOT NULL REFERENCES crm_customer_entitlement(id),
 request_id VARCHAR(36) NOT NULL, fingerprint VARCHAR(64) NOT NULL,
 occurred_at TIMESTAMP WITH TIME ZONE NOT NULL, result VARCHAR(16) NOT NULL CHECK(result IN ('COMPLETED','CANCELLED')),
 note VARCHAR(2000), executor_user_id VARCHAR(36) NOT NULL, executor_name VARCHAR(128) NOT NULL, recorder_user_id VARCHAR(36) NOT NULL,
 created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY (enterprise_id,customer_id) REFERENCES crm_customer(enterprise_id,id),
 UNIQUE(enterprise_id,customer_id,request_id)
);
CREATE INDEX ix_crm_service_use_history ON crm_customer_service_use(enterprise_id,customer_id,occurred_at,id);
