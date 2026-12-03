ALTER TABLE crm_customer ADD COLUMN contact_name VARCHAR(128);
ALTER TABLE crm_customer ADD COLUMN phone VARCHAR(33);
ALTER TABLE crm_customer ADD COLUMN email VARCHAR(254);
ALTER TABLE crm_customer ADD COLUMN membership_number VARCHAR(128);
ALTER TABLE crm_customer ADD COLUMN membership_tier VARCHAR(128);
ALTER TABLE crm_customer ADD COLUMN membership_status VARCHAR(16)
    CHECK (membership_status IN ('ACTIVE', 'EXPIRED', 'SUSPENDED'));
ALTER TABLE crm_customer ADD COLUMN membership_expires_on DATE;
