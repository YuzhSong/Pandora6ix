ALTER TABLE crm_customer ADD COLUMN owner_expires_at TIMESTAMP WITH TIME ZONE;

-- Confirmed migration policy: previous unlimited allocations must be explicitly reassigned.
UPDATE crm_customer SET owner_user_id=NULL,granted_fields=NULL,service_instruction=NULL,
    version=version+1 WHERE owner_user_id IS NOT NULL;
CREATE INDEX idx_crm_contact_expiry ON crm_customer(enterprise_id,owner_expires_at);
