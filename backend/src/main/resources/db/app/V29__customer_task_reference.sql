ALTER TABLE task ADD COLUMN customer_id VARCHAR(36);
ALTER TABLE task ADD CONSTRAINT fk_task_customer FOREIGN KEY(enterprise_id,customer_id) REFERENCES crm_customer(enterprise_id,id);
CREATE INDEX ix_task_customer ON task(enterprise_id,customer_id);

INSERT INTO enterprise_tag(id,enterprise_id,name,color_hex,creator_user_id)
SELECT RANDOM_UUID(),e.id,'与客户开会','#8B9DCC',
 (SELECT MIN(u.id) FROM app_user u WHERE u.enterprise_id=e.id)
FROM enterprise e WHERE EXISTS(SELECT 1 FROM app_user u WHERE u.enterprise_id=e.id)
AND NOT EXISTS(SELECT 1 FROM enterprise_tag t WHERE t.enterprise_id=e.id AND t.name='与客户开会');

INSERT INTO enterprise_tag(id,enterprise_id,name,color_hex,creator_user_id)
SELECT RANDOM_UUID(),e.id,'拜访客户','#69AFA3',
 (SELECT MIN(u.id) FROM app_user u WHERE u.enterprise_id=e.id)
FROM enterprise e WHERE EXISTS(SELECT 1 FROM app_user u WHERE u.enterprise_id=e.id)
AND NOT EXISTS(SELECT 1 FROM enterprise_tag t WHERE t.enterprise_id=e.id AND t.name='拜访客户');
