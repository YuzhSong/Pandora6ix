ALTER TABLE crm_customer_followup ADD COLUMN location VARCHAR(160);

-- Allocate IDs in creation order for personal profiles that predate automatic numbering.
MERGE INTO crm_customer c
USING (
    SELECT pending.id, pending.enterprise_id,
           COALESCE(existing.max_number, -1) +
             ROW_NUMBER() OVER (PARTITION BY pending.enterprise_id ORDER BY pending.created_at, pending.id) AS next_number
    FROM crm_customer pending
    LEFT JOIN (
        SELECT enterprise_id, MAX(CAST(SUBSTRING(mall_user_id,4) AS DECIMAL(20,0))) AS max_number
        FROM crm_customer WHERE mall_user_id IS NOT NULL GROUP BY enterprise_id
    ) existing ON existing.enterprise_id=pending.enterprise_id
    WHERE pending.customer_type='PERSONAL' AND pending.mall_user_id IS NULL
) allocation
ON c.enterprise_id=allocation.enterprise_id AND c.id=allocation.id
WHEN MATCHED THEN UPDATE SET c.mall_user_id=CONCAT('cus',
    CASE WHEN LENGTH(CAST(allocation.next_number AS VARCHAR)) < 4
         THEN LPAD(CAST(allocation.next_number AS VARCHAR),4,'0')
         ELSE CAST(allocation.next_number AS VARCHAR) END);
