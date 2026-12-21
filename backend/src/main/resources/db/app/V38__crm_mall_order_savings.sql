ALTER TABLE crm_mall_order
    ADD COLUMN savings_amount DECIMAL(17, 2) CHECK (savings_amount >= 0);
