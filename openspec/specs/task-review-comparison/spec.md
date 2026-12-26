# task-review-comparison Specification

## Purpose
Define the Android task re-review comparison against the appropriate visible historical snapshot, including permission enforcement and unavailable-history behavior.
## Requirements
### Requirement: 任务复审展示修改前后值
系统 SHALL 在 Android 任务审批详情顶部展示可见历史快照与本次提交之间的字段变化，保留现有审批操作。

#### Scenario: 待审中再次提交
- **WHEN** 用户编辑同一待审任务
- **THEN** 对比前一次送审快照，仅列出变化字段，忽略人员和标签顺序变化

#### Scenario: 修改已批准任务
- **WHEN** 已生效任务再次送审
- **THEN** 对比本次提交前最近的已批准快照，跳过驳回及未生效申请

#### Scenario: 缺少可见快照
- **WHEN** 首次提交或历史快照不可见
- **THEN** 首次提交不展示差异，复审缺少快照时提示无法对比，服务端不泄露无权查看的历史内容
