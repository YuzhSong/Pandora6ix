# Proposal

## Why

Android 客户时间轴混列不同类型的记录，查找历史跟进和订单需要逐页浏览。劳动合同按组织展开，查找员工和即将到期的合同需要多次点击。

## What Changes

- 客户时间轴按记录类型筛选，并从时间轴打开原记录。
- 客户档案和劳动合同目录采用任务发布的 `@` 搜索交互。
- 客户列表和详情移除顶栏刷新入口。档案主导航单排横滑，时间轴筛选位于客户名片上方。
- 劳动合同首页按状态查找可见员工的合同，结果内支持继续按姓名搜索。

## Capabilities

### New Capabilities

- `android-customer-contract-navigation` — Android 客户记录和劳动合同的查阅流程。

### Modified Capabilities

## Impact

Android 界面与客户端请求复用现有客户授权、合同可见范围和服务端接口。
