## Why

同名可以属于不同客户。联系方式冲突必须在保存前阻止，并在并发写入时仍然有效。

## What Changes

- **BREAKING** 同一租户内手机号、非空邮箱各自唯一。冲突不能通过确认继续保存。
- 保留来源客户编号唯一性，提供只读冲突检查。

## Capabilities

### New Capabilities

- `customer-contact-uniqueness`：客户建档、编辑和导入的联系方式唯一性。

## Impact

默认 CRM 客户接口、H2 数据库、Web、Android、演示数据和验收用例。
