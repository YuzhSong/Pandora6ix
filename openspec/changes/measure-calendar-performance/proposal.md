## Why

本周需要开展性能测试、下周验收汇报，现有需求有查询均值 1 秒和导图 2 秒目标，但缺少固定规模的原始实测证据。

## What Changes

- 增加仅用于本机隔离数据库的真实 HTTP 性能测量工具，覆盖 100、1000、10000 条本人任务。
- 记录月历、任务列表、统计和导图的耗时、响应字节、错误率与分页完整性。
- 形成可复现报告，明确接口测试与 Android 真机、云端测试的边界。
- 第三方对象存储开通及头像、合同附件迁移暂缓。

## Capabilities

### New Capabilities
- `performance-baseline`: 隔离数据集、真实 HTTP 测量和可追溯报告。

### Modified Capabilities

无业务需求变更。

## Impact

仅增加 backend/scripts 测试工具与 docs/testing 证据，不修改业务 API、数据库迁移或部署配置。
