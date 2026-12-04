## Why

首页「每日事项」目前只保存在 Android 本机 SharedPreferences。重新安装或换设备后记录无法恢复，用户希望将各账号的待办永久保存在云端，并在切换账号时显示当前账号自己的内容。

## What Changes

- 为个人待办新增后端数据库表和受登录身份约束的查询、保存、删除接口。
- Android 首页从后端读取、写入待办，并将该账号已有的本机记录安全迁移到后端。
- 保留现有待办内容、完成状态和起止日期时间的展示与编辑行为；账号之间互不可见。

## Capabilities

### New Capabilities

- `personal-daily-items`: 个人待办的云端持久化、账号隔离及本机数据迁移。

### Modified Capabilities

无。

## Impact

Android 首页每日事项数据源、本地数据迁移、后端 `/api/v1` 接口、数据库迁移与相应测试。无需新增基础设施服务。
