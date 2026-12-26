-- Read-only, works before V40. Do not print contact details.
WITH contacts AS (
    SELECT enterprise_id, id, customer_type, 'phone' AS field_name, NULLIF(TRIM(phone), '') AS contact_key FROM crm_customer
    UNION ALL
    SELECT enterprise_id, id, customer_type, 'email', NULLIF(LOWER(TRIM(email)), '') FROM crm_customer
), audit AS (
    SELECT enterprise_id, id, customer_type, field_name,
           MIN(id) OVER (PARTITION BY enterprise_id, field_name, contact_key) AS group_id,
           COUNT(*) OVER (PARTITION BY enterprise_id, field_name, contact_key) AS occurrences
    FROM contacts WHERE contact_key IS NOT NULL
)
SELECT * FROM audit WHERE occurrences > 1 ORDER BY enterprise_id, field_name, group_id, id;
