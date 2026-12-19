## Why

客户与员工的跟进关系当前被限制为“一个客户只有一个负责人”，无法让多名员工共同跟进同一客户，也无法让一名员工跟进多个客户并查看分配详情。同时 Android 客户界面在文案、字段、分配入口、记录新增入口上与 Web/后端契约不一致，客户资料存在空字段残留横线的问题。本次统一分配模型、字段契约与三端界面。

## What Changes

- **BREAKING** 客户联系人由单负责人改为多对多：新增客户-员工关联持久化，分配接口改为追加/多选语义，支持查看分配详情与撤销单个联系人；历史按单 `owner_user_id` 的权限判定改为按多名联系人判定。
- 分配联系人时“服务说明”改为必填；撤销与权限校验随多联系人模型调整。
- 创始人账号文案调整：“下属负责的客户”改为“下属跟进客户”，“我负责的客户”改为“本人跟进客户”；员工账号去掉“我负责的客户”范围；“客户列表”改为“联系安排”，客户卡片显示有效期截止日期。
- 新增客户表单：来源选择“其他”时出现具体来源输入框；会员详情新增会员备注、会员权益已省金额、活动参与次数、未中奖次数；商城与订单字段改为订单编号、收货人、手机号、收货地址、交易单号、快递公司、快递单号、商品信息、订单金额、实付金额、订单状态、下单时间、支付状态。
- 客户详情去掉“会员权益”与“时间轴”两个分区，时间轴内容直接展示在客户资料下方；修复客户资料中无信息字段仍渲染分隔横线的问题。
- 客户界面右上角“分配联系人”按钮移除；卡片“分配客户”改为“分配联系人”，点击“联系人：XXX”可查看/继续分配；分配界面支持多选客户与多选员工。
- Android 客户详情在“跟进记录”“活动记录”分区新增记录，格式与 Web 一致，提交后列表与 Web 同步。
- 通过数据库写入方式补充客户消费、活动和员工跟进演示数据。

## Capabilities

### New Capabilities
- `crm-customer-contacts`: 客户与员工的多对多联系人分配、分配详情可见性、写入权限与服务说明必填约束。
- `crm-customer-profile-fields`: 客户来源“其他”具体来源、会员详情扩展字段与商城订单字段的契约与校验。
- `android-crm-customer-workspace`: Android 客户列表/卡片/详情的文案、分区、字段展示、分配入口与空白字段分隔线行为。
- `android-customer-record-entry`: Android 端在跟进记录/活动记录分区新增记录并与服务端同步的行为。
- `web-crm-customer-allocation`: Web 端分配联系人界面的多选与字段对齐行为。

### Modified Capabilities

无（主 specs 中无 CRM 相关 capability；相关历史变更尚未归档）。

## Impact

- 后端：`CrmCustomerService`、`CustomerRecordAccess`、`CustomerServiceWorkspace`、`CrmCustomerRecordsService`、`CrmManagementWorkflow`、`Contracts`、`db/app` 新增 Flyway 迁移、OpenAPI、回归测试。
- Android：`CustomerRepository`、`CustomerProfilesScreen`、`CustomerDirectoryContent`、`CrmComponents`、`CustomerManagementForms`、`CustomerAssignmentFields`、`CustomerAssignmentState`、`MainActivity` 及相关单测/设备测试。
- Web：`CustomerAllocationDialog`、`CrmCustomerDialog`、`CustomerWorkspace`、`crmCustomers.ts` 及相关测试。
- 数据：`deploy` 下通过 API 写入 H2 数据库的演示数据脚本。
- 三端保持独立可构建；不新增基础设施服务、凭证或数据库表以外的业务表。
