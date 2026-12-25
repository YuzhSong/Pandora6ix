# H2 数据字典

[关系与约束](README.md) · 默认配置 V40。按建表版本排列，字段反映完成全部迁移后的结构，表名链接指向首次定义。`?` 表示可空，`timestamptz` 表示 H2 的 `TIMESTAMP WITH TIME ZONE`。列名按 SQL 中的小写形式显示。省略 Flyway 元数据、默认值和检查表达式。

## enterprise

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(id)`

`id varchar(36)`、`login_domain varchar(128)`、`name varchar(128)`、`status varchar(24)`、`business_timezone varchar(64)?`、`version bigint`、`created_at timestamptz`

- `unique(login_domain)`

## org_unit

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`name varchar(128)`、`kind varchar(24)`、`parent_id varchar(36)?`、`version bigint`

- `foreign key(enterprise_id) references enterprise(id)`
- `foreign key(enterprise_id, parent_id) references org_unit(enterprise_id, id)`
- `unique(enterprise_id, id)`

## role

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(code)`

`code varchar(32)`

## user_role

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(enterprise_id, user_id, role_code)`

`enterprise_id varchar(36)`、`user_id varchar(36)`、`role_code varchar(32)`

- `foreign key(enterprise_id, user_id) references app_user(enterprise_id, id)`
- `foreign key(role_code) references role(code)`

## auth_session

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(token_hash)`

`token_hash varchar(64)`、`enterprise_id varchar(36)`、`user_id varchar(36)`、`expires_at timestamptz`、`revoked boolean`

- `foreign key(enterprise_id, user_id) references app_user(enterprise_id, id)`

## enterprise_tag

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`name varchar(64)`、`color_hex varchar(7)`、`creator_user_id varchar(36)`、`version bigint`

- `foreign key(enterprise_id) references enterprise(id)`
- `foreign key(enterprise_id, creator_user_id) references app_user(enterprise_id, id)`
- `unique(enterprise_id, id)`

## task_assignment

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`task_id varchar(36)`、`recipient_user_id varchar(36)`、`execution_status varchar(32)`、`progress_percent integer`、`activated_at timestamptz?`、`completion_source varchar(32)?`、`completed_by_user_id varchar(36)?`、`completed_at timestamptz?`、`version bigint`、`work_status varchar(16)`、`current_member boolean`

- `foreign key(enterprise_id, completed_by_user_id) references app_user(enterprise_id, id)`
- `foreign key(enterprise_id, recipient_user_id) references app_user(enterprise_id, id)`
- `foreign key(enterprise_id, task_id) references task(enterprise_id, id)`
- `unique(enterprise_id, id)`
- `unique(enterprise_id, task_id, recipient_user_id)`

## task_tag

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(enterprise_id, task_id, tag_id)`

`enterprise_id varchar(36)`、`task_id varchar(36)`、`tag_id varchar(36)`

- `foreign key(enterprise_id, tag_id) references enterprise_tag(enterprise_id, id)`
- `foreign key(enterprise_id, task_id) references task(enterprise_id, id)`

## task_progress_record

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`assignment_id varchar(36)`、`actor_user_id varchar(36)`、`progress_percent integer`、`note clob?`、`recorded_at timestamptz`

- `foreign key(enterprise_id, actor_user_id) references app_user(enterprise_id, id)`
- `foreign key(enterprise_id, assignment_id) references task_assignment(enterprise_id, id)`

## task_completion_request

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`assignment_id varchar(36)`、`requested_by_user_id varchar(36)`、`submitted_note clob?`、`requested_at timestamptz`、`decision varchar(24)`、`decided_by_user_id varchar(36)?`、`decision_note clob?`、`decided_at timestamptz?`、`version bigint`

- `foreign key(enterprise_id, assignment_id) references task_assignment(enterprise_id, id)`
- `foreign key(enterprise_id, decided_by_user_id) references app_user(enterprise_id, id)`
- `foreign key(enterprise_id, requested_by_user_id) references app_user(enterprise_id, id)`
- `unique(enterprise_id, id)`

## work_log

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`author_user_id varchar(36)`、`work_date date`、`primary_tag_id varchar(36)?`、`published_at timestamptz`、`version bigint`

- `foreign key(enterprise_id, author_user_id) references app_user(enterprise_id, id)`
- `foreign key(enterprise_id, primary_tag_id) references enterprise_tag(enterprise_id, id)`
- `unique(enterprise_id, author_user_id, id)`
- `unique(enterprise_id, author_user_id, work_date)`
- `unique(enterprise_id, id)`

## work_log_entry

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`author_user_id varchar(36)`、`work_log_id varchar(36)`、`client_entry_key varchar(128)`、`content clob`、`display_order integer`、`recorded_at timestamptz`、`version bigint`

- `foreign key(enterprise_id, author_user_id, work_log_id) references work_log(enterprise_id, author_user_id, id)`
- `unique(enterprise_id, author_user_id, id)`
- `unique(enterprise_id, work_log_id, client_entry_key)`

## work_log_tag

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(enterprise_id, work_log_id, tag_id)`

`enterprise_id varchar(36)`、`work_log_id varchar(36)`、`tag_id varchar(36)`

- `foreign key(enterprise_id, tag_id) references enterprise_tag(enterprise_id, id)`
- `foreign key(enterprise_id, work_log_id) references work_log(enterprise_id, id)`

## company_important_item

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`publisher_user_id varchar(36)`、`title varchar(255)`、`content clob`、`display_order integer`、`version bigint`、`created_at timestamptz`

- `foreign key(enterprise_id, publisher_user_id) references app_user(enterprise_id, id)`
- `unique(enterprise_id, id)`

## personal_important_selection_state

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(enterprise_id, owner_user_id)`

`enterprise_id varchar(36)`、`owner_user_id varchar(36)`、`has_manual_selection boolean`、`version bigint`

- `foreign key(enterprise_id, owner_user_id) references app_user(enterprise_id, id)`

## personal_important_selection

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(enterprise_id, owner_user_id, entry_id)`

`enterprise_id varchar(36)`、`owner_user_id varchar(36)`、`entry_id varchar(36)`、`display_order integer`

- `foreign key(enterprise_id, owner_user_id) references personal_important_selection_state(enterprise_id, owner_user_id)`
- `foreign key(enterprise_id, owner_user_id, entry_id) references work_log_entry(enterprise_id, author_user_id, id)`

## api_idempotency

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(enterprise_id, actor_user_id, operation, idempotency_key)`

`enterprise_id varchar(36)`、`actor_user_id varchar(36)`、`operation varchar(200)`、`idempotency_key varchar(128)`、`request_hash varchar(64)`、`response_json clob`、`created_at timestamptz`

- `foreign key(enterprise_id, actor_user_id) references app_user(enterprise_id, id)`

## enterprise_initialization_lock

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(id)`

`id integer`

## enterprise_initialization_replay

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(scope_hash, idempotency_key)`

`scope_hash varchar(64)`、`idempotency_key varchar(128)`、`request_hash varchar(64)`、`response_json clob`、`created_at timestamptz`

## app_user

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`login_name varchar(128)`、`password_hash varchar(255)`、`display_name varchar(128)`、`org_unit_id varchar(36)?`、`supervisor_user_id varchar(36)?`、`job_title varchar(128)?`、`status varchar(24)`、`version bigint`、`gender varchar(6)?`、`id_number varchar(18)?`、`phone_number varchar(24)?`、`employment_status varchar(24)`、`departure_date date?`、`avatar_image clob?`

- `foreign key(enterprise_id) references enterprise(id)`
- `foreign key(enterprise_id, org_unit_id) references org_unit(enterprise_id, id)`
- `foreign key(enterprise_id, supervisor_user_id) references app_user(enterprise_id, id)`
- `unique(enterprise_id, id)`
- `unique(enterprise_id, login_name)`

## task_review

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`task_id varchar(36)`、`reviewer_user_id varchar(36)`、`submitted_by_user_id varchar(36)`、`task_version bigint`、`submitted_snapshot clob`、`decision varchar(24)`、`attempt_no integer`、`submitted_at timestamptz`、`version bigint`、`decided_by_user_id varchar(36)?`、`decision_note clob?`、`decided_at timestamptz?`、`review_kind varchar(8)`

- `foreign key(enterprise_id, decided_by_user_id) references app_user(enterprise_id, id)`
- `foreign key(enterprise_id, reviewer_user_id) references app_user(enterprise_id, id)`
- `foreign key(enterprise_id, submitted_by_user_id) references app_user(enterprise_id, id)`
- `foreign key(enterprise_id, task_id) references task(enterprise_id, id)`
- `unique(enterprise_id, id)`
- `unique(enterprise_id, task_id, attempt_no)`

## task

[V1 建表](../../backend/src/main/resources/db/migration/V1__business_core.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`creator_user_id varchar(36)`、`task_kind varchar(24)`、`title varchar(255)`、`description clob?`、`priority_level integer`、`start_date date`、`end_date date`、`time_kind varchar(24)`、`start_minute integer?`、`end_minute integer?`、`review_status varchar(24)`、`primary_tag_id varchar(36)?`、`version bigint`、`created_at timestamptz`、`series_id varchar(36)?`、`recurrence_label varchar(1000)?`、`occurrence_date date?`、`company_wide boolean`、`completion_status varchar(24)`、`customer_id varchar(36)?`

- `foreign key(enterprise_id, creator_user_id) references app_user(enterprise_id, id)`
- `foreign key(enterprise_id, customer_id) references crm_customer(enterprise_id, id)`
- `foreign key(enterprise_id, primary_tag_id) references enterprise_tag(enterprise_id, id)`
- `unique(enterprise_id, id)`

## notification

[V4 建表](../../backend/src/main/resources/db/migration/V4__notifications.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`user_id varchar(36)`、`kind varchar(24)`、`task_id varchar(36)`、`assignment_id varchar(36)?`、`title varchar(200)`、`body varchar(1000)`、`dedupe_key varchar(200)`、`due_at timestamptz?`、`created_at timestamptz`、`read_at timestamptz?`、`event_type varchar(24)?`

- `foreign key(enterprise_id, task_id) references task(enterprise_id, id)`
- `foreign key(enterprise_id, user_id) references app_user(enterprise_id, id)`
- `unique(enterprise_id, id)`

## credential_handoff

[V5 建表](../../backend/src/main/resources/db/migration/V5__credential_handoffs.sql) · `primary key(enterprise_id, user_id)`

`enterprise_id varchar(36)`、`user_id varchar(36)`、`state varchar(16)`、`encrypted_password varchar(2048)?`、`hash_fingerprint varchar(64)?`、`expires_at timestamptz?`

- `foreign key(enterprise_id, user_id) references app_user(enterprise_id, id)`

## personnel_change

[V6 建表](../../backend/src/main/resources/db/migration/V6__personnel_lifecycle.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`user_id varchar(36)`、`actor_user_id varchar(36)`、`kind varchar(24)`、`effective_date date`、`recorded_at timestamptz`、`before_values clob`、`after_values clob`、`actor_display_name varchar(128)?`、`actor_login_name varchar(128)?`

- `foreign key(enterprise_id, actor_user_id) references app_user(enterprise_id, id)`
- `foreign key(enterprise_id, user_id) references app_user(enterprise_id, id)`

## operation_log

[V8 建表](../../backend/src/main/resources/db/migration/V8__operation_logs.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`actor_user_id varchar(36)?`、`object_id varchar(36)?`、`object_type varchar(64)`、`module varchar(64)`、`action varchar(64)`、`source varchar(64)`、`result varchar(24)`、`summary varchar(512)`、`occurred_at timestamptz`、`request_id varchar(128)?`、`failure_reason varchar(1000)?`、`before_values clob?`、`after_values clob?`、`actor_display_name varchar(128)?`、`actor_login_name varchar(128)?`、`object_label varchar(512)?`、`before_version bigint?`、`after_version bigint?`

- `foreign key(enterprise_id, actor_user_id) references app_user(enterprise_id, id)`

## push_device

[V10 建表](../../backend/src/main/resources/db/migration/V10__push_notification_delivery.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`user_id varchar(36)`、`installation_id varchar(36)`、`registration_id varchar(256)`、`active boolean`、`created_at timestamptz`、`updated_at timestamptz`

- `foreign key(enterprise_id, user_id) references app_user(enterprise_id, id)`
- `unique(installation_id)`

## notification_push_delivery

[V10 建表](../../backend/src/main/resources/db/migration/V10__push_notification_delivery.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`notification_id varchar(36)`、`push_device_id varchar(36)`、`status varchar(16)`、`attempt_count integer`、`next_attempt_at timestamptz`、`locked_until timestamptz?`、`delivered_at timestamptz?`、`last_http_status integer?`、`created_at timestamptz`

- `foreign key(enterprise_id, notification_id) references notification(enterprise_id, id)`
- `foreign key(push_device_id) references push_device(id)`
- `unique(notification_id, push_device_id)`

## work_log_comment

[V16 建表](../../backend/src/main/resources/db/migration/V16__work_log_comments.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`work_log_id varchar(36)`、`author_user_id varchar(36)`、`content varchar(500)`、`created_at timestamptz`

- `foreign key(enterprise_id, author_user_id) references app_user(enterprise_id, id)`
- `foreign key(enterprise_id, work_log_id) references work_log(enterprise_id, id)`
- `unique(enterprise_id, id)`

## crm_customer

[V18 建表](../../backend/src/main/resources/db/app/V18__crm_customer_directory.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`name varchar(128)`、`customer_type varchar(16)`、`source varchar(16)`、`source_customer_id varchar(128)`、`created_at timestamptz`、`version bigint`、`contact_name varchar(128)?`、`phone varchar(33)?`、`email varchar(254)?`、`membership_number varchar(128)?`、`membership_tier varchar(128)?`、`membership_status varchar(16)?`、`membership_expires_on date?`、`department_id varchar(36)?`、`owner_user_id varchar(36)?`、`mall_records varchar(500000)?`、`granted_fields varchar(4000)?`、`service_instruction varchar(2000)?`、`owner_expires_at timestamptz?`、`is_member boolean`、`source_detail varchar(256)?`、`mall_user_id varchar(24)?`、`phone_key varchar(33)?`、`email_key varchar(512)?`

- `foreign key(department_id) references org_unit(id) on delete set null`
- `foreign key(enterprise_id) references enterprise(id)`
- `foreign key(enterprise_id, owner_user_id) references app_user(enterprise_id, id)`
- `unique(enterprise_id, id)`
- [V39](../../backend/src/main/resources/db/app/V39__personal_customers_only.sql) 约束 `customer_type` 的默认值与唯一允许值为 `PERSONAL`
- `unique(enterprise_id, mall_user_id)`
- `unique(enterprise_id, source, source_customer_id)`
- [V40](../../backend/src/main/resources/db/app/V40__unique_customer_contacts.sql) 生成比较键，分别约束 `unique(enterprise_id, phone_key)` 和 `unique(enterprise_id, email_key)`，允许多个空邮箱

## crm_customer_activity

[V19 建表](../../backend/src/main/resources/db/app/V19__crm_app_operations.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`customer_id varchar(36)`、`activity_type varchar(64)`、`title varchar(128)`、`occurred_on date`、`note varchar(2000)?`、`created_at timestamptz`、`executor_user_id varchar(36)?`、`executor_name varchar(128)?`、`recorder_user_id varchar(36)?`

- `foreign key(enterprise_id, customer_id) references crm_customer(enterprise_id, id)`

## crm_customer_entitlement

[V19 建表](../../backend/src/main/resources/db/app/V19__crm_app_operations.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`customer_id varchar(36)`、`kind varchar(16)`、`title varchar(128)`、`note varchar(2000)?`、`status varchar(16)`、`created_at timestamptz`、`completed_at timestamptz?`、`version bigint`、`enabled boolean`

- `foreign key(enterprise_id, customer_id) references crm_customer(enterprise_id, id)`

## crm_employment_contract

[V22 建表](../../backend/src/main/resources/db/app/V22__employment_contracts.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`employee_user_id varchar(36)?`、`title varchar(128)`、`start_date date`、`end_date date`、`notes varchar(2000)?`、`attachment_id varchar(36)?`、`attachment_name varchar(180)?`、`version bigint`、`signer_name varchar(128)?`、`job_title varchar(128)?`、`duties varchar(2000)?`、`work_location varchar(256)?`、`compensation varchar(1000)?`、`monthly_salary decimal(12, 2)?`

- `foreign key(enterprise_id, employee_user_id) references app_user(enterprise_id, id)`
- `unique(enterprise_id, id)`

## personal_daily_item

[V24 建表](../../backend/src/main/resources/db/migration/V24__personal_daily_items.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`owner_user_id varchar(36)`、`content varchar(20000)`、`done boolean`、`start_date date`、`end_date date`、`start_minute integer?`、`end_minute integer?`、`created_at timestamptz`、`updated_at timestamptz`

- `foreign key(enterprise_id, owner_user_id) references app_user(enterprise_id, id)`

## crm_customer_service_use

[V27 建表](../../backend/src/main/resources/db/app/V27__customer_service_workspace.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`customer_id varchar(36)`、`entitlement_id varchar(36)`、`request_id varchar(36)`、`fingerprint varchar(64)`、`occurred_at timestamptz`、`result varchar(16)`、`note varchar(2000)?`、`executor_user_id varchar(36)`、`executor_name varchar(128)`、`recorder_user_id varchar(36)`、`created_at timestamptz`

- `foreign key(enterprise_id, customer_id) references crm_customer(enterprise_id, id)`
- `foreign key(entitlement_id) references crm_customer_entitlement(id)`
- `unique(enterprise_id, customer_id, request_id)`

## crm_customer_followup

[V27 建表](../../backend/src/main/resources/db/app/V27__customer_service_workspace.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`customer_id varchar(36)`、`request_id varchar(36)`、`fingerprint varchar(64)`、`occurred_at timestamptz`、`method varchar(64)`、`content varchar(2000)`、`feedback varchar(2000)?`、`outcome varchar(2000)?`、`next_contact_at timestamptz?`、`activity_id varchar(36)?`、`executor_user_id varchar(36)`、`executor_name varchar(128)`、`recorder_user_id varchar(36)`、`created_at timestamptz`、`location varchar(160)?`

- `foreign key(enterprise_id, customer_id) references crm_customer(enterprise_id, id)`
- `unique(enterprise_id, customer_id, request_id)`

## crm_customer_contact_plan

[V28 建表](../../backend/src/main/resources/db/app/V28__crm_management_workflow.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`customer_id varchar(36)`、`due_at timestamptz`、`instruction varchar(2000)`、`executor_user_id varchar(36)`、`executor_name varchar(128)`、`status varchar(16)`、`source_followup_id varchar(36)?`、`completed_followup_id varchar(36)?`、`recorder_user_id varchar(36)`、`version bigint`、`created_at timestamptz`、`updated_at timestamptz`

- `foreign key(enterprise_id, customer_id) references crm_customer(enterprise_id, id)`
- `unique(enterprise_id, source_followup_id)`

## crm_customer_order_index

[V28 建表](../../backend/src/main/resources/db/app/V28__crm_management_workflow.sql) · `primary key(id)`

`id varchar(80)`、`enterprise_id varchar(36)`、`customer_id varchar(36)`、`record_id varchar(8)`、`occurred_at timestamptz?`、`title varchar(4000)?`、`order_number varchar(4000)?`、`created_at timestamptz`

- `foreign key(enterprise_id, customer_id) references crm_customer(enterprise_id, id)`

## crm_customer_index_version

[V28 建表](../../backend/src/main/resources/db/app/V28__crm_management_workflow.sql) · `primary key(enterprise_id, customer_id)`

`enterprise_id varchar(36)`、`customer_id varchar(36)`、`version bigint`

- `foreign key(enterprise_id, customer_id) references crm_customer(enterprise_id, id)`

## crm_internal_event

[V32 建表](../../backend/src/main/resources/db/app/V32__crm_relationship_records.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`title varchar(160)`、`event_date date`、`location varchar(160)`、`note varchar(2000)?`

- `foreign key(enterprise_id) references enterprise(id)`
- `unique(enterprise_id, id)`

## crm_internal_event_guest

[V32 建表](../../backend/src/main/resources/db/app/V32__crm_relationship_records.sql) · `primary key(enterprise_id, event_id, customer_id)`

`enterprise_id varchar(36)`、`event_id varchar(36)`、`customer_id varchar(36)`

- `foreign key(enterprise_id, customer_id) references crm_customer(enterprise_id, id)`
- `foreign key(enterprise_id, event_id) references crm_internal_event(enterprise_id, id)`

## crm_member_award

[V32 建表](../../backend/src/main/resources/db/app/V32__crm_relationship_records.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`customer_id varchar(36)`、`award_month date`、`kind varchar(12)`、`title varchar(160)`、`value_amount decimal(12, 2)`、`note varchar(2000)?`

- `foreign key(enterprise_id, customer_id) references crm_customer(enterprise_id, id)`

## crm_customer_contact

[V33 建表](../../backend/src/main/resources/db/app/V33__crm_customer_contacts.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`customer_id varchar(36)`、`user_id varchar(36)`、`granted_fields varchar(4000)?`、`service_instruction varchar(2000)?`、`expires_at timestamptz`、`version bigint`

- `foreign key(enterprise_id, customer_id) references crm_customer(enterprise_id, id)`
- `foreign key(enterprise_id, user_id) references app_user(enterprise_id, id)`
- `unique(enterprise_id, customer_id, user_id)`

## crm_mall_order

[V35 建表](../../backend/src/main/resources/db/app/V35__crm_mall_orders.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`customer_id varchar(36)`、`period_id varchar(36)`、`order_number varchar(128)`、`ordered_at timestamptz`、`order_amount decimal(17, 2)`、`counted boolean`、`product varchar(2000)`、`order_fields clob`、`fingerprint varchar(64)`、`created_at timestamptz`、`savings_amount decimal(17, 2)?`

- `foreign key(enterprise_id, customer_id, period_id) references crm_mall_membership_period(enterprise_id, customer_id, id)`
- `unique(enterprise_id, order_number)`

## crm_mall_membership_period

[V35 建表](../../backend/src/main/resources/db/app/V35__crm_mall_orders.sql) · `primary key(id)`

`id varchar(36)`、`enterprise_id varchar(36)`、`customer_id varchar(36)`、`starts_on date`、`ends_before date`

- `foreign key(enterprise_id, customer_id) references crm_customer(enterprise_id, id)`
- `unique(enterprise_id, customer_id, id)`
- `unique(enterprise_id, customer_id, starts_on)`
