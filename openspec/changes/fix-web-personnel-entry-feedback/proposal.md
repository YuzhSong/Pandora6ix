## Why

新增人员时，保存提示可能与实际组织归属不一致。批量录入的连带错误和偏移行号增加了排查时间，同名团队也容易选错。

## What Changes

- 核对新增人员返回的组织、上级和角色。
- 只让通过校验的行占用批次内的登录账号，并报告 CSV 原始行号。
- 在新增和编辑人员时显示完整组织路径。

## Capabilities

### New Capabilities

### Modified Capabilities

- `organization-directory` 补充新增人员确认、批量错误定位和组织选择要求。

## Impact

涉及 Web 人员保存、CSV 导入和人员表单。
