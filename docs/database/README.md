# 数据库设计

[数据字典 · 45 张表、409 个字段](tables.md) · [公共迁移](../../backend/src/main/resources/db/migration/) · [默认业务迁移](../../backend/src/main/resources/db/app/) · [接口](../api/README.md)

默认使用 H2 2.5.252 文件库。数据字典依据空库运行 Flyway V1–V40 后的结构整理，排除 `flyway_schema_history`。后端通过 [BusinessDb](../../backend/src/main/java/com/pandora6ix/backend/repository/BusinessDb.java) 和领域服务直接执行 SQL，实体关系以 DDL、事务内读写和 DTO 转换为准。

## 组织、人员与合同

```mermaid
erDiagram
    enterprise ||--o{ org_unit : contains
    org_unit o|--o{ org_unit : parent
    enterprise ||--o{ app_user : employs
    org_unit o|--o{ app_user : membership
    app_user o|--o{ app_user : supervises
    app_user ||--o{ user_role : holds
    role ||--o{ user_role : grants
    app_user ||--o{ auth_session : authenticates
    app_user ||--o| credential_handoff : receives
    app_user ||--o{ personnel_change : history
    app_user o|--o{ crm_employment_contract : signs
    app_user o|--o{ operation_log : acts
```

- 企业登录域全局唯一，登录名按企业唯一。`org_unit.parent_id` 表达组织树，`app_user.supervisor_user_id` 表达汇报关系。两者影响不同授权判断。人员调岗沿用原账号 ID，历史变动保留前后值。
- 证件号和归一化手机号重复检查见 [DirectoryService](../../backend/src/main/java/com/pandora6ix/backend/service/DirectoryService.java)。组织负责人占位、最后一名有效管理员等由服务校验，不能仅凭列定义判断业务合法性。
- 密码哈希、会话令牌摘要、限时交付密文分表保存。头像保存在人员数据内。合同只存条款、数值月薪和附件引用，原件存文件系统。外键允许历史未绑定合同，新建入口要求同时创建人员。

## 任务、日报与消息

```mermaid
erDiagram
    app_user ||--o{ task : creates
    task ||--o{ task_review : attempts
    task ||--o{ task_assignment : assigns
    app_user ||--o{ task_assignment : executes
    task_assignment ||--o{ task_progress_record : records
    task_assignment ||--o{ task_completion_request : submits
    task ||--o{ task_tag : tagged
    enterprise_tag ||--o{ task_tag : labels
    app_user ||--o{ work_log : publishes
    work_log ||--o{ work_log_entry : contains
    work_log ||--o{ work_log_comment : receives
    work_log ||--o{ work_log_tag : tagged
    enterprise_tag ||--o{ work_log_tag : labels
    work_log_entry ||--o{ personal_important_selection : selected
    app_user ||--o{ personal_daily_item : owns
    app_user ||--o{ notification : receives
    notification ||--o{ notification_push_delivery : queues
    push_device ||--o{ notification_push_delivery : targets
```

同一企业中，审核按 `task_id + attempt_no` 区分，执行关系按 `task_id + recipient_user_id` 唯一。`current_member` 区分当前与历史执行人。重复任务的各次实例分别保存，`series_id` 用于定位系列。`task.completion_status` 代表共享完成状态，申请保留发起执行关系，验收事务更新全部当前成员。

日报按企业、作者和 `work_date` 唯一。`published_at` 决定修改窗口。条目在同篇内用 `client_entry_key` 去重。重要条目选择以企业、作者、条目复合外键防止引用他人内容，选择状态表区分未手选与手选为空。每日事项有独立起止日期和分钟数，预填到草稿后才可能成为日报内容。

通知写入有去重索引，每个通知和设备对只创建一条投递记录。查询待投递项使用状态、下次尝试及租约截止时间索引。系统日志按企业、时间和 ID 翻页。`api_idempotency` 保存可重放的命令结果，企业初始化另有锁及重放表。

## 客户服务与商城

```mermaid
erDiagram
    crm_customer ||--o{ crm_customer_contact : authorizes
    app_user ||--o{ crm_customer_contact : serves
    crm_customer ||--o{ crm_customer_followup : records
    crm_customer ||--o{ crm_customer_contact_plan : schedules
    crm_customer ||--o{ crm_customer_activity : joins
    crm_customer ||--o{ crm_customer_entitlement : owns
    crm_customer_entitlement ||--o{ crm_customer_service_use : uses
    crm_customer ||--o{ crm_internal_event_guest : invited
    crm_internal_event ||--o{ crm_internal_event_guest : includes
    crm_customer ||--o{ crm_member_award : receives
    crm_customer ||--o{ crm_mall_membership_period : renews
    crm_mall_membership_period ||--o{ crm_mall_order : contains
```

- 客户按企业、来源、来源编号唯一。所有客户均为个人，建档时分配 `mall_user_id`，同企业内唯一。旧 `owner_user_id` 与多联系人表并存，按有效期合并。同一客户与员工只允许一条联系人关系。
- 跟进和权益使用分别以企业、客户、请求 ID 去重。联系计划区分来源跟进与完成该计划的跟进。[订单读取](../../backend/src/main/java/com/pandora6ix/backend/service/CustomerOrders.java)将 `crm_customer_order_index` 与 `crm_mall_order` 合并。同一租户、同一客户、相同订单号优先采用归档行。历史索引记录原 `mall_records` 下标；只带会员资料的行不建索引。
- 历史索引在读取时按客户版本更新。`crm_customer_index_version.version` 使用 `-1 - 客户版本` 区分新旧索引规则，旧索引首次读取时重建。只刷新派生索引，不改写档案或订单。
- 商城订单按企业和订单编号唯一，复合外键确保周期属于同一客户。周期采用 `[starts_on, ends_before)`，服务按上海时区判断下单日、拒绝重叠周期。总消费按 `counted` 累加 `order_amount`。已省金额单独存 `DECIMAL(17,2)`，历史空值代表未知，不能从实付差额推算。相同订单的有效来源数据可在重导入时原位补齐空值，不新增订单、不覆盖非空金额。

## 迁移和维护

| 版本 | 主要内容 |
|---|---|
| V1–V10 | 企业与任务基础、审批、人员、通知、账号交付、头像、审计和推送 |
| V11–V17 | 修改审批、重复任务、公司范围、执行成员、留言及共享完成 |
| V18–V23 | 默认 CRM 客户、资料、部门、合同及负责人 |
| V24–V28 | 公共每日事项，默认合同条款、字段授权、客户服务及计划 |
| V29–V34 | 客户引用、到期、会员标识、活动与奖励、多联系人、自定义类型 |
| V35–V38 | 商城订单与周期、客户编号、跟进位置、合同月薪和已省金额 |
| V39 | 默认客户仅允许个人；有历史非个人档案时中止升级 |
| V40 | 按租户分别约束手机号和非空邮箱，保留来源客户编号约束 |

Flyway 合并目录后按版本排序，公共目录含 V24。历史 `dev2` 使用公共目录与 [db/crm](../../backend/src/main/resources/db/crm/)，其中 V18–V23 与默认配置同号异义，V25 限制客户为 `PERSON`。禁止混用库文件或将三个目录同时启用。

1. 在独立副本验证升级和空库初始化。新版本应检查两条迁移序列的版本冲突，保留已发布脚本校验和。
2. 备份须覆盖一致时间点的 H2 文件、合同附件及恢复所需的独立密钥。停写并关闭文件库后复制，避免直接复制正在写入的数据库。
3. 恢复到隔离目录后核对迁移历史、人员登录、任务与日报关系、订单汇总及附件下载。仅切回旧程序不会撤销迁移。

## 个人客户迁移与备份

默认库在升级前和生成清理副本后，各运行一次[联系方式冲突查询](../../backend/scripts/customer-contact-conflicts.sql)。按租户、字段和分组 ID 核对客户 ID。结果非空时暂停升级，由业务方核实原始资料，禁止按姓名自动合并或删除个人客户。最终副本查询应返回零行。

[V40](../../backend/src/main/resources/db/app/V40__unique_customer_contacts.sql) 通过两个生成列建立独立的联合唯一约束。手机号按去除首尾空格后的值比较，邮箱在此基础上转小写，空值映射为 `NULL`。若副本迁移失败，应以备份重新制作副本，避免在部分执行的 H2 DDL 上重复升级。

[默认库 V39](../../backend/src/main/resources/db/app/V39__personal_customers_only.sql) 和 [dev2 V25](../../backend/src/main/resources/db/crm/V25__personal_customers_only.sql) 增加单值约束和默认值，不自动删除。含其他类型的库先做离线预检。两种库分别处理。

1. 在升级前停止写入并关闭应用，确认没有其他 H2 连接。使用受限目录保存备份、清单和新库，另行备份合同附件。以下命令从 `backend/` 执行，使用 JDK 21 和项目依赖的 H2。通过环境提供当前数据库的 `PANDORA_DB_USER` 和 `PANDORA_DB_PASSWORD`。
2. [离线工具](../../backend/scripts/PersonalCustomers.java)复制数据库并核验字节摘要，只读打开备份。预览按租户和客户主键列出删除行数、任务解绑数以及是否包含旧商城资料。逐项核对，含旧资料时另查订单内容。没有匹配项的库可直接按正常流程升级。

```powershell
$h2 = "$HOME/.m2/repository/com/h2database/h2/2.5.252/h2-2.5.252.jar"
java -cp $h2 scripts/PersonalCustomers.java preview ./data/pandora.mv.db ./backup.mv.db
```

3. 清单覆盖该库全部非个人档案。如有任何一项未获批准，停止处理。批准后用预览末行的完整摘要绑定本次备份，若有新写入，重新停写、备份和确认。

```powershell
$approved = Read-Host '已确认的备份 SHA-256'
java -cp $h2 scripts/PersonalCustomers.java prepare ./backup.mv.db ./clean.mv.db $approved
```

4. 工具仅在新副本中按依赖顺序清理订单、会员周期、历史索引、授权、跟进、活动、权益、奖励和邀请关系。内部活动主体、共享任务、操作审计、组织及员工保留。历史任务只解除客户引用。隔离库另按业务参与人、业务、权益使用、权益和会员依赖处理。
5. 只使用成功退出且打印 `PREPARED COPY ONLY` 的副本。先在隔离环境升级副本，按租户比对个人客户及其记录、组织、员工、共享任务和活动。失败时停用副本，保留原库。正式切换需另行授权，停写期间核对原库与批准的备份仍相同，回退时恢复原应用、原库及配套附件。
