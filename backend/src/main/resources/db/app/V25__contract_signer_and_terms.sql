ALTER TABLE crm_employment_contract ALTER COLUMN employee_user_id DROP NOT NULL;
ALTER TABLE crm_employment_contract ADD COLUMN signer_name VARCHAR(128);
ALTER TABLE crm_employment_contract ADD COLUMN job_title VARCHAR(128);
ALTER TABLE crm_employment_contract ADD COLUMN duties VARCHAR(2000);
ALTER TABLE crm_employment_contract ADD COLUMN work_location VARCHAR(256);
ALTER TABLE crm_employment_contract ADD COLUMN compensation VARCHAR(1000);
ALTER TABLE crm_employment_contract ADD CONSTRAINT crm_contract_signer_required
    CHECK(employee_user_id IS NOT NULL OR signer_name IS NOT NULL);
