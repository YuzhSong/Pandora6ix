ALTER TABLE crm_employment_contract ADD COLUMN monthly_salary DECIMAL(12,2);
ALTER TABLE crm_employment_contract ADD CONSTRAINT crm_contract_monthly_salary_nonnegative
    CHECK (monthly_salary IS NULL OR monthly_salary >= 0);
