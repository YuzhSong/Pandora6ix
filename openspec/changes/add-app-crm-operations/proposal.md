## Why

App 已可联调客户读取。日常维护需要在同一档案下登记客户、线下活动、会员权益和服务完成情况。

## What Changes

- 提供 App 可调用的客户新增与编辑接口。
- 提供客户活动记录及权益与服务记录的创建和分页读取接口，支持更新权益与服务完成状态。
- 更新 Flyway、OpenAPI、Android 联调说明和权限及回归测试。

## Capabilities

### New Capabilities

### Modified Capabilities

- `crm-customer-directory` 增加档案写入和关联记录，依赖 `add-crm-customer-import`。

## Impact

涉及 Spring Boot 后端和 App 接口契约。初始字段与权限用于联调，正式范围待甲方确认。
