ALTER TABLE crm_customer ADD COLUMN mall_user_id VARCHAR(24);
ALTER TABLE crm_customer ADD CONSTRAINT uq_crm_mall_user UNIQUE (enterprise_id, mall_user_id);
CREATE SEQUENCE crm_mall_user_number START WITH 0 MINVALUE 0;

CREATE TABLE crm_mall_membership_period (
    id VARCHAR(36) PRIMARY KEY,
    enterprise_id VARCHAR(36) NOT NULL,
    customer_id VARCHAR(36) NOT NULL,
    starts_on DATE NOT NULL,
    ends_before DATE NOT NULL,
    CHECK (starts_on < ends_before),
    UNIQUE (enterprise_id, customer_id, id),
    UNIQUE (enterprise_id, customer_id, starts_on),
    FOREIGN KEY (enterprise_id, customer_id) REFERENCES crm_customer(enterprise_id, id)
);

CREATE TABLE crm_mall_order (
    id VARCHAR(36) PRIMARY KEY,
    enterprise_id VARCHAR(36) NOT NULL,
    customer_id VARCHAR(36) NOT NULL,
    period_id VARCHAR(36) NOT NULL,
    order_number VARCHAR(128) NOT NULL,
    ordered_at TIMESTAMP WITH TIME ZONE NOT NULL,
    order_amount DECIMAL(17, 2) NOT NULL CHECK (order_amount >= 0),
    counted BOOLEAN NOT NULL,
    product VARCHAR(2000) NOT NULL,
    order_fields CLOB NOT NULL,
    fingerprint VARCHAR(64) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (enterprise_id, order_number),
    FOREIGN KEY (enterprise_id, customer_id, period_id)
        REFERENCES crm_mall_membership_period (enterprise_id, customer_id, id)
);
CREATE INDEX ix_crm_mall_order_date ON crm_mall_order(enterprise_id, ordered_at, id);
CREATE INDEX ix_crm_mall_order_customer ON crm_mall_order(enterprise_id, customer_id, ordered_at, id);
CREATE INDEX ix_crm_mall_order_period ON crm_mall_order(enterprise_id, customer_id, period_id);
