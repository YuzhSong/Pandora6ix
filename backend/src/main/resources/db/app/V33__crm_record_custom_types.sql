-- Allow specific "其他" method/activity type text to be stored in the type column.
ALTER TABLE crm_customer_followup ALTER COLUMN method SET DATA TYPE VARCHAR(64);

ALTER TABLE crm_customer_activity RENAME TO crm_customer_activity_legacy;
CREATE TABLE crm_customer_activity (
    id VARCHAR(36) PRIMARY KEY,
    enterprise_id VARCHAR(36) NOT NULL,
    customer_id VARCHAR(36) NOT NULL,
    activity_type VARCHAR(64) NOT NULL,
    title VARCHAR(128) NOT NULL,
    occurred_on DATE NOT NULL,
    note VARCHAR(2000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    executor_user_id VARCHAR(36),
    executor_name VARCHAR(128),
    recorder_user_id VARCHAR(36),
    FOREIGN KEY (enterprise_id, customer_id) REFERENCES crm_customer(enterprise_id, id)
);
INSERT INTO crm_customer_activity(id, enterprise_id, customer_id, activity_type, title, occurred_on, note, created_at, executor_user_id, executor_name, recorder_user_id)
SELECT id, enterprise_id, customer_id, activity_type, title, occurred_on, note, created_at, executor_user_id, executor_name, recorder_user_id
FROM crm_customer_activity_legacy;
DROP TABLE crm_customer_activity_legacy;
CREATE INDEX ix_crm_customer_activity_page ON crm_customer_activity(enterprise_id, customer_id, occurred_on, id);
