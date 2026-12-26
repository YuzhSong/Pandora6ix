## Why

导入后需要在管理后台找到客户档案，确认来源和编号是否正确。

## What Changes

- Web 增加只读客户档案及导入成功后的核对入口。
- 客户列表支持按客户名称或来源客户编号搜索，保留已有权限和分页规则。

## Capabilities

### New Capabilities

### Modified Capabilities

- `crm-customer-directory` 增加导入后核对，依赖 `add-crm-customer-import`。

## Impact

涉及 Web 管理后台、Spring Boot 列表接口和 OpenAPI 契约。
