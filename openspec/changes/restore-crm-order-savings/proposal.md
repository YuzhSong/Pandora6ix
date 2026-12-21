## Why
回退后的商城订单可记录订单金额和会员周期。本单已省及周期累计已省需要在同一录入流程中恢复。

## What Changes
- 手动录单及商城 Excel 支持登记本单已省金额。
- 在累计消费旁展示所选会员周期累计已省。
- 支持订单编号查重与冲突反馈，兼容旧模板和无已省金额的历史订单。

## Capabilities
### New Capabilities
- `crm-mall-order-savings` 订单优惠登记、周期汇总及防重复。

### Modified Capabilities

## Impact
复用 V38 已部署的字段、既有归档 API、客户详情及商城导入页面。
