## Context

见 proposal.md - Why。当前实现位于 Android 客户端 `ui/crm` 展示层：

- `CustomerDetailLoaded` 在顶部渲染分区选择行，选择“时间轴”时额外渲染 `CrmTimelineFilters` 行，形成第二行菜单；`CustomerValue` 直接展示 JSON 原始字符串。
- 时间轴接口返回的 `occurredAt` 来自 H2 `TIMESTAMP WITH TIME ZONE` 的字符串化结果，带有偏移量（如 `+08:00` 或 `Z`）。
- “分配联系人”当前是页面内容区顶部的 `fillMaxWidth()` 按钮；`PandoraTopBar` 已有 `actions` 槽位。
- 客户列表归属范围当前使用 `FlowRow` 与默认字号的选择控件。

`BusinessTime.kt` 里已有面向 UTC `Z` 字符串的 Calendar 格式化工具，但时间轴值可能携带任意偏移量，故采用可解析任意偏移的方式。

## Goals / Non-Goals

**Goals:**
- 时间轴分区菜单保持单行，筛选控件迁移到客户姓名下方并可展开切换。
- 时间轴“发生时间”按北京时间无时区后缀展示。
- “分配联系人”收敛为顶部栏右上角紧凑按钮。
- 归属范围三项单行、小字号展示。

**Non-Goals:**
- 不修改后端接口、字段格式、权限或数据模型。
- 不调整 `BusinessTime.kt` 现有工具函数的既有语义。
- 不改动客户列表、分配流程的既有业务行为。

## Decisions

- **时间轴筛选**：移除顶部 `CrmTimelineFilters` 行及其专用滚动状态，在 `LazyColumn` 中 `CustomerProfileHeader` 之后、仅 `section == "timeline"` 时插入筛选控件。控件以收起态展示当前筛选，点击展开为 `FlowRow` 的紧凑选项，选择后回调 `onTimelineType` 并收起。备选方案是保留一行但仍放在顶部，会违背单行菜单要求。
- **时间格式化**：在 `CustomerValue` 中对标签“发生时间”做格式化：解析 ISO 偏移时间（兼容 `T`/空格分隔）后换算到 `Asia/Shanghai`，输出 `yyyy-MM-dd HH:mm`；解析失败回退原值。复用同文件已使用的 `java.time`，不引入新依赖。备选方案是直接截断后缀，会误处理 `Z`（UTC）值。
- **分配按钮**：使用 `PandoraTopBar` 的 `actions` 插槽传入不带 `fillMaxWidth()` 的 `CrmAction`，删除原整行按钮区块。备选方案是改用纯图标按钮，但会丢失文字含义。
- **归属范围选择**：`CustomerDirectoryContent` 由 `FlowRow` 改为可横向滚动的单行 `Row`；为 `CrmChoice` 增加默认 `labelLarge` 的 `labelStyle` 参数，归属范围传入 `caption` 字号并启用 `compact`。备选方案是新增独立组件，会增加维护面。

## Risks / Trade-offs

- [顶部栏新增文字按钮可能影响高度或换行] → 使用紧凑 `CrmAction` 且不占满宽度，仅在有分配能力时显示。
- [时间戳格式异常导致格式化失败] → `runCatching` 回退原始字符串，保证不崩溃。
- [窄屏下三项归属范围仍在同一行但需滚动] → 使用 `horizontalScroll` 保证不换行，符合规格场景。
