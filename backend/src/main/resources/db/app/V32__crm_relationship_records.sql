CREATE TABLE crm_internal_event (
    id VARCHAR(36) PRIMARY KEY,
    enterprise_id VARCHAR(36) NOT NULL REFERENCES enterprise(id),
    title VARCHAR(160) NOT NULL,
    event_date DATE NOT NULL,
    location VARCHAR(160) NOT NULL,
    note VARCHAR(2000),
    UNIQUE (enterprise_id, id)
);

CREATE INDEX ix_crm_internal_event_date ON crm_internal_event(enterprise_id, event_date, id);

CREATE TABLE crm_internal_event_guest (
    enterprise_id VARCHAR(36) NOT NULL,
    event_id VARCHAR(36) NOT NULL,
    customer_id VARCHAR(36) NOT NULL,
    PRIMARY KEY (enterprise_id, event_id, customer_id),
    FOREIGN KEY (enterprise_id, event_id) REFERENCES crm_internal_event(enterprise_id, id),
    FOREIGN KEY (enterprise_id, customer_id) REFERENCES crm_customer(enterprise_id, id)
);

CREATE TABLE crm_member_award (
    id VARCHAR(36) PRIMARY KEY,
    enterprise_id VARCHAR(36) NOT NULL,
    customer_id VARCHAR(36) NOT NULL,
    award_month DATE NOT NULL CHECK (EXTRACT(DAY FROM award_month) = 1),
    kind VARCHAR(12) NOT NULL CHECK (kind IN ('GIFT', 'DRAW')),
    title VARCHAR(160) NOT NULL,
    value_amount DECIMAL(12,2) NOT NULL CHECK (value_amount >= 0),
    note VARCHAR(2000),
    FOREIGN KEY (enterprise_id, customer_id) REFERENCES crm_customer(enterprise_id, id)
);

CREATE INDEX ix_crm_member_award_month ON crm_member_award(enterprise_id, award_month, id);
