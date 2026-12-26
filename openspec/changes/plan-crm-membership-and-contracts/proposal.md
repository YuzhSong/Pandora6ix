## Why

按最新甲方口径收缩 CRM，拆成可独立验收的批次。

## What Changes

- 第一批移除 Web 的客户和订单批量导入入口，保留客户逐个录入及历史订单查阅。
- 后续实现创始人勾选开通一年会员，到期后失去有效会员资格。银行发放是背景猜测。
- 后续保存逐次赠礼和中奖记录，并分别保留创始人分配联系人与创建活动的权限边界。
- 后续增加合同结构化薪资和发给员工的到期前 60 天及 30 天短信。

## Capabilities

### New Capabilities

- `crm-membership-and-contract-planning` — 分批落实已确认的 CRM 范围。

### Modified Capabilities

无。

## Impact

第一批只调整 Web。后续可能涉及 Android、后端、Flyway 与短信渠道。
