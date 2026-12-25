-- Fail closed until the separately approved offline cleanup has run.
ALTER TABLE crm_customer ADD CONSTRAINT ck_crm_personal_only CHECK (kind = 'PERSON');
ALTER TABLE crm_customer ALTER COLUMN kind SET DEFAULT 'PERSON';
