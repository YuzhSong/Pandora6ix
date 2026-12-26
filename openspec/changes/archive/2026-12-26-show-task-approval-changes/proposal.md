## Why
审批人只能看到送审内容，无法判断重复提交的任务改了哪些信息。

## What Changes
- 返回同一任务中有权查看的对比快照。
- Android 审批详情顶部逐项展示修改前后值，保留完整任务内容和审批操作。

## Capabilities
### New Capabilities
- `task-review-comparison` 提供任务复审版本对比。

### Modified Capabilities
无。

## Impact
涉及后端审批响应、OpenAPI、Android 审批详情和回归测试。无需迁移。
