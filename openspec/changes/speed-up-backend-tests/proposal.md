## Why
后端集成测试反复执行生产级 BCrypt(12) 密码计算，导致合并验证耗时较长。用户要求缩短测试并保留有效验证。
## What Changes
- 允许密码计算成本通过配置注入，默认维持 12。
- 仅测试资源使用成本 4，保留全部业务断言和生产密码策略。
## Capabilities
### New Capabilities
- `backend-test-efficiency`: 测试使用较低计算成本，生产默认强度保持一致。
### Modified Capabilities
无。
## Impact
IdentityService 初始化、测试配置及验证说明；不增加业务接口或数据库表。

仅 Android/文档/OpenSpec 变更不再触发云端后端/Web 发布；手动发布入口保留。
