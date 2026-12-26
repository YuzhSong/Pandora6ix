ALTER TABLE crm_customer ADD COLUMN owner_user_id VARCHAR(36);
ALTER TABLE crm_customer ADD CONSTRAINT fk_crm_customer_owner
    FOREIGN KEY (enterprise_id, owner_user_id) REFERENCES app_user(enterprise_id, id);
