CREATE TABLE personal_daily_item (
 id VARCHAR(36) PRIMARY KEY,
 enterprise_id VARCHAR(36) NOT NULL,
 owner_user_id VARCHAR(36) NOT NULL,
 content VARCHAR(20000) NOT NULL,
 done BOOLEAN NOT NULL DEFAULT FALSE,
 start_date DATE NOT NULL,
 end_date DATE NOT NULL,
 start_minute INT,
 end_minute INT,
 created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
 CONSTRAINT fk_personal_daily_item_owner FOREIGN KEY(enterprise_id, owner_user_id) REFERENCES app_user(enterprise_id, id),
 CONSTRAINT ck_personal_daily_item_minutes CHECK (
   (start_minute IS NULL AND end_minute IS NULL)
   OR (start_minute BETWEEN 0 AND 1439 AND end_minute BETWEEN 0 AND 1439)
 ),
 CONSTRAINT ck_personal_daily_item_dates CHECK (end_date >= start_date)
);
CREATE INDEX idx_personal_daily_item_owner_id ON personal_daily_item(enterprise_id, owner_user_id, id);
CREATE INDEX idx_personal_daily_item_owner_date ON personal_daily_item(enterprise_id, owner_user_id, start_date);
