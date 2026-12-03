ALTER TABLE crm_customer ADD COLUMN department_id VARCHAR(36);
ALTER TABLE crm_customer ADD CONSTRAINT fk_crm_customer_department
    FOREIGN KEY (department_id) REFERENCES org_unit(id) ON DELETE SET NULL;
CREATE INDEX ix_crm_customer_department_page ON crm_customer(enterprise_id, department_id, created_at, id);
