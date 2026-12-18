## Context

当前后端 `crm_customer` 以单列 `owner_user_id` 表达客户-员工关系，`granted_fields`、`service_instruction`、`owner_expires_at` 均挂在客户行上；`CustomerRecordAccess` 与 `CrmCustomerService.list/detail` 的可见性判定全部围绕该单值（见 `CustomerRecordAccess.java:16-27`、`CrmCustomerService.java:302-412`）。Android 与 Web 的分配界面都是单客户单选员工。详见 proposal.md - Why 与本次调研的代码事实。

约束：三端独立可构建；不新增业务 API 之外的基础设施；员工可见范围不放开（第 3 项仅文案）；后端为 H2 + Flyway + JdbcTemplate，无 ORM。

## Goals / Non-Goals

**Goals:**
- 一个客户可关联多名员工作为联系人，一名员工可关联多个客户；每名联系人可独立持有字段授权、服务说明与有效期。
- 分配的可见/写入权限按“当前用户是否为该客户的有效联系人”判定，且不放宽管理员/非负责人代录的限制。
- 三端字段与文案对齐，Android 客户详情支持新增跟进/活动记录。

**Non-Goals:**
- 不实现员工查看全部客户的权限放开（第 3 项只改文案）。
- 不引入新的身份体系、组织层级规则或基础设施服务。
- 不在本变更中重写跟进/活动记录的业务规则（沿用既有 `CrmFollowupCreate`/`CrmActivityCreate` 契约）。

## Decisions

### D1 客户-联系人关系用独立关联表，作为唯一权威来源

新增 Flyway 迁移 `V33__crm_customer_contacts.sql`：`crm_customer_contact(id, enterprise_id, customer_id, user_id, granted_fields, service_instruction, expires_at, version)`，主键 `(enterprise_id, id)`，`UNIQUE(enterprise_id, customer_id, user_id)`，并把现有 `owner_user_id` 非空且未过期的行迁移为一条联系人记录。`crm_customer` 上的旧列保留为**镜像**：`contacts` 写入时同步刷新镜像（首位联系人及其授权/有效期/服务说明），保证老接口与老测试继续读到 `ownerUserId/ownerExpiresAt/granted_fields/service_instruction`。权威源为关联表，权限判定以关联表为准并对镜像做兼容读取。

理由：多对多需要行级授权与有效期，挂客户行无法表达不同联系人不同授权。替代方案（在 `granted_fields` 里塞 JSON）会破坏现有字段级授权查询与审计，故不采用。保留镜像列是为兼容既有测试与三端契约，代价是每次分配需双写（在同一事务内完成）。

### D2 新增多联系人接口，保留单负责人接口作为兼容镜像

新增 `PATCH /crm/customers/{id}/contacts`（请求体 `CrmCustomerContactsCommand(expectedVersion, contacts: List<ContactEntry>)`，`ContactEntry` 含 `userId`、`visibleFields`、`serviceInstruction`（必填非空）、`ownerExpiresAt`（未来时间））与 `GET /crm/customers/{id}/contacts`。`contacts` 对关联表做全量替换（按期望版本校验后删旧插新），并把列表首位镜像写入 `crm_customer` 的单负责人列，使既有 `view/detail` 字段与老接口保持一致。原 `PATCH /crm/customers/{id}/owner` 保留旧请求体和单人语义。存在多位有效联系人时返回 409，防止旧客户端覆盖多人分配。

理由：仓库有 40+ 处集成测试与三端调用依赖 `/owner` 与 `ownerUserId` 镜像字段；完全移除会引发大规模回归。镜像方案让旧客户端继续访问单联系人客户。多人客户需要使用新版多联系人入口调整。全量替换保证一次提交内多人授权一致；追加由客户端带上已有联系人实现。

### D3 权限判定从单负责人改为“当前用户的有效联系人行”

`CustomerRecordAccess.customer()` 在读取客户行后，把“当前 actor 在该客户的有效联系人行（存在且 `expires_at > now`）”的 `granted_fields` 合并为内部视图属性 `_viewer_grants`，`allowed()` 改为读取该属性；`lock=true` 时要求 actor 是该客户的有效联系人（full 用户除外）。`executor()`、`requireExecutor()` 保持不变：full 用户仍不能代录，非 full 只能把执行人设为本人。管理员只读不改写的边界不变。

理由：把权限差异收敛在一处内部视图属性，避免改动散落到每个记录服务。`CrmCustomerService.list` 的 `mine`/`subordinates` 过滤与 `assignment` 过滤改为基于关联表 `EXISTS` 子查询；卡片“联系人”显示改为关联表中的姓名列表。

### D4 字段扩展复用既有存储

“来源其他具体来源”作为 `crm_customer` 新列 `source_detail`（可空，仅 `source=OTHER` 时写入/校验）。会员备注、会员权益已省金额、活动参与次数、未中奖次数与订单字段均沿用 `crm_customer.mall_records` 的中文键白名单（现有 `CustomerFieldGrants.MALL` 已包含这些键），在表单层分组呈现；新增订单字段“手机号”加入白名单。理由：与现有 Web 导入/授权/时间轴解析一致，无需新增结构化表。

### D5 时间轴内容内联到“客户资料”分区

Android 客户详情去掉 `timeline`、`entitlements` 两个分区 tab；`profile` 分区在客户资料字段卡片下方直接渲染时间轴列表（沿用 `repository.timeline` 与既有 `CustomerTimelineCard`），不再提供单独分区切换。Web 端保留自身工作台结构（需求仅针对 App 客户界面）。

### D6 造数通过 API 写入 H2

扩展/新增 `deploy` 下脚本，通过后端 API 向演示企业写入跟进、活动与商城订单记录，落到默认 H2 文件库；不写 Flyway 迁移（避免影响生产环境）。

## Risks / Trade-offs

- [多对多迁移破坏历史单负责人权限口径] → 迁移时把有效 `owner_user_id` 原样搬入关联表；迁移脚本幂等；回归测试覆盖 full/非 full/主管/到期联系人四类角色的读写。
- [全量替换导致前端漏带已有联系人而误删关联] → `GET /contacts` 提供分配详情，Android/Web 在打开分配页时以该接口结果初始化草稿；服务端对空联系人列表只允许显式撤销。
- [服务说明必填与撤销冲突] → 仅新增/保留联系人时校验必填；撤销分配走空列表，不校验服务说明。
- [卡片显示多名联系人使布局变长] → 卡片只显示联系人姓名摘要（逗号分隔）与最早到期日，完整分配详情在点击后查看。
- [关联表查询使客户列表变慢] → 用 `EXISTS` 半连接与索引 `(enterprise_id, customer_id, user_id)`；分页仍以客户为单位，不因联系人多行而重复。

## Migration Plan

1. 应用新 Flyway 迁移（新增关联表 + 历史数据搬迁 + 新列 `source_detail`）。
2. 部署后端新接口与权限判定；OpenAPI 与回归测试同步更新。
3. 部署 Web 分配弹窗多选改造。
4. 发布 Android 客户端改造；旧 App 可以继续使用 `/owner` 操作单联系人客户。已有多人分配的客户通过新版入口调整。
5. 运行造数脚本补充演示数据。
6. 回滚：回退代码后删除新迁移行并恢复从 `crm_customer` 旧列读取（旧列未删除，可临时支撑）。

## Open Questions

无。第 6 项分配模型、第 3 项可见范围、第 4 项造数环境均已由用户确认。
