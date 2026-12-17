ALTER TABLE crm_customer ADD COLUMN is_member BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE crm_customer SET is_member=TRUE
WHERE NULLIF(TRIM(membership_number),'') IS NOT NULL
   OR NULLIF(TRIM(membership_tier),'') IS NOT NULL
   OR membership_status IS NOT NULL OR membership_expires_on IS NOT NULL;

-- Preserve the scope of historical membership grants without exposing retired fields.
UPDATE crm_customer SET granted_fields=REPLACE(REPLACE(granted_fields,'membershipTier','isMember'),'membershipStatus','isMember')
WHERE granted_fields LIKE '%membershipTier%' OR granted_fields LIKE '%membershipStatus%';
