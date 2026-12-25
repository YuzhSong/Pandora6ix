-- Do not rewrite historical contacts. Run scripts/customer-contact-conflicts.sql first.
ALTER TABLE crm_customer ADD COLUMN phone_key VARCHAR(33)
    GENERATED ALWAYS AS (NULLIF(TRIM(phone), ''));
ALTER TABLE crm_customer ADD COLUMN email_key VARCHAR(512)
    GENERATED ALWAYS AS (NULLIF(LOWER(TRIM(email)), ''));
ALTER TABLE crm_customer ADD CONSTRAINT uq_crm_customer_phone UNIQUE NULLS DISTINCT (enterprise_id, phone_key);
ALTER TABLE crm_customer ADD CONSTRAINT uq_crm_customer_email UNIQUE NULLS DISTINCT (enterprise_id, email_key);
