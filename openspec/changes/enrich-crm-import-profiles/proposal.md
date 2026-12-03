## Why

客户导入当前只覆盖身份与来源。甲方还需要联系客户、核对商访联系人和识别会员资格。

## What Changes

- CSV 增加可选联系人、电话、邮箱及会员资料，继续接受旧的四列表。
- 客户详情返回新增字段。活动、订单和权益明细继续使用关联记录。

## Capabilities

### New Capabilities

### Modified Capabilities

- `crm-customer-directory` 扩充客户档案，依赖 `add-crm-customer-import`、`add-crm-import-verification` 和 `add-app-crm-operations`。

## Impact

涉及 Web 导入与档案、App 客户详情、OpenAPI 和独立 CRM Flyway 迁移。
