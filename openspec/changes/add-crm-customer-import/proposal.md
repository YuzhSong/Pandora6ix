## Why

客户资料分散在商城、会员服务和线下业务中。二期先打通 Web 批量导入与 App 客户档案查询，便于确认字段和跨端流程。

## What Changes

- Web 增加 CSV 模板、上传预览、逐行纠错及导入结果。
- 后端保存客户档案，按企业和来源标识查重，整批提交并记录审计。
- 提供供 App 联调的客户列表和详情接口。

## Capabilities

### New Capabilities

- `crm-customer-directory` 提供客户档案导入与读取。

### Modified Capabilities

## Impact

涉及 Web 后台、Spring Boot API、Flyway 迁移和 API 契约。App 可通过 API 联调。首批正式数据、更多角色、商城同步和历史订单范围待甲方确认。劳动合同由独立需求处理。
