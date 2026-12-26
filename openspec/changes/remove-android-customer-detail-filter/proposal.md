## Why
客户详情顶部已有分区切换，资料下方的时间轴筛选重复占用空间。用户要求只保留顶部栏。
## What Changes
- 移除详情资料下方的筛选折叠按钮与类型选项。
- 客户资料下的时间轴固定显示所有有权查看的记录，保留分页与原记录入口。
- 保留顶部客户资料、订单消费、跟进记录和活动记录分区及权限限制。
## Capabilities
### New Capabilities
- `android-customer-detail-navigation`: 客户详情仅保留顶部导航与完整授权时间轴。
### Modified Capabilities
无。
## Impact
仅 Android 客户详情及对应设备测试。不改后端接口、Web、数据库或部署。
