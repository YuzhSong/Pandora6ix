## Why

验收范围仅含自然人客户。双类型入口允许写入无法办理个人商城业务的档案，影响联系人权限、订单和统计口径。

## What Changes

- **BREAKING** 拒绝非个人客户输入，移除双端类型选择与专属字段。
- 针对历史企业客户提供离线备份、预览与按批准范围清理，迁移禁止新增非个人数据。

## Capabilities

### New Capabilities
- `personal-customer-only` 统一个人客户契约及历史数据保护。

### Modified Capabilities

无。

## Impact

Android、Web、默认 CRM API、H2 迁移、测试和文档。企业租户和人员模型保持不变。
