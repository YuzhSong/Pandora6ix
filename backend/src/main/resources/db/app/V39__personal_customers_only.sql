-- Fail closed until the separately approved offline cleanup has run.
ALTER TABLE crm_customer ADD CONSTRAINT ck_crm_personal_only CHECK (customer_type = 'PERSONAL');
ALTER TABLE crm_customer ALTER COLUMN customer_type SET DEFAULT 'PERSONAL';
