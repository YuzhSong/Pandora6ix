## Why

Android 从详情返回时列表重新定位到顶部。旧档案订单和商城订单使用不同的权限判断，导致员工看不到已授权订单。

## What Changes

- 保留目录位置与筛选，将新旧订单按客户统一读取。
- **BREAKING** 停用活动和旧统计授权，分离客户联系电话与订单收货电话。

## Capabilities

### New Capabilities

- `customer-order-visibility`：客户目录返回、双来源订单读取与授权边界。

## Impact

Android 客户目录、Web 客户及订单视图、后端订单、联系人与时间线、测试和文档。无历史数据删除。
