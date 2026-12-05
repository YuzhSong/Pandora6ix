## Why

首次合同属于员工建档流程，独立新增及后续换绑账号会造成合同归属混乱。现有档案需要直接补传、替换和修改。

## What Changes

- **BREAKING** 禁止独立创建合同，首次合同仅随账号原子创建。
- 合同管理与员工卡片取消新增、待关联及员工换绑入口；修改时锁定所属员工。
- 已有合同支持修改条款及替换原附件。本次云端所有期次按员工最新第一期合同更新，保留档案ID。

## Capabilities

### New Capabilities
- `personnel-contract-maintenance`: 合同随人员建档与固定归属维护。

### Modified Capabilities

## Impact

Web 合同入口、服务端创建与编辑接口、OpenAPI、回归测试。无新增数据库表及迁移。不删除现有档案。
