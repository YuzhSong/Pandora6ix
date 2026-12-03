## Why

管理员登记劳动合同后需要更正录错的签约员工。当前详情只显示原员工，且接口禁止变更关联。

## What Changes

- 支持管理员在劳动合同详情更正签约员工。
- 保存后按新员工的当前部门归类，并按最新关联执行详情和 PDF 的访问控制。

## Capabilities

### Modified Capabilities

- `phase2-crm` 增加劳动合同签约员工的维护。

## Impact

涉及 Web 合同表单和现有合同更新 API。沿用合同的员工字段和附件存储。
