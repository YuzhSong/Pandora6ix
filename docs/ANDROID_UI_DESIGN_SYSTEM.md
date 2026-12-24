# Android 界面规范

[Web 界面规范](WEB_UI_DESIGN_SYSTEM.md) · [主题](../android/app/src/main/java/com/pandora6ix/app/ui/theme/) · [共用组件](../android/app/src/main/java/com/pandora6ix/app/ui/components/)

## 页面与导航

[应用入口](../android/app/src/main/java/com/pandora6ix/app/MainActivity.kt)底栏依次为首页、公司、日志、地图、我的。首页聚合每日事项与工作信息，公司页承载日历、任务汇总、成员和客户入口，地图进入 AI 探索馆。审批与个人设置从“我的”进入。显示入口时读取账号能力，页面内再次处理后端拒绝、数据失效和空列表。

从消息打开详情后返回原列表。审批、任务、日报和客户记录按稳定 ID 重新读取详情，避免把日历或时间轴摘要直接当成完整记录。切换账号需清理前一账号的业务状态。保持表单的返回、取消与提交含义一致。

## 主题与版式

[Theme.kt](../android/app/src/main/java/com/pandora6ix/app/ui/theme/Theme.kt) 的 `PandoraTheme` 同时提供语义色、Material 3 与主题插画。基础主题为暖米、薄荷、晴空、樱花、紫藤。插画主题为奶油单车、凉风习习、农场乐园、春日郊游、冬日乐园、专心致志、童话公主。未知主题回落暖米。素材来源见 [Android 说明](../android/README.md)。

| 用途 | 组件或尺寸 |
|---|---|
| 页面与面板 | `PandoraSpacing` 默认水平边距和面板内边距 16 dp，标题到内容 12 dp，区块间距 24 dp，列表项水平 12 dp、垂直 8 dp |
| 排版 | `PandoraTypography` 的展示与标题用 28、24、20、18 sp，正文 16 或 14 sp，标签 14 或 12 sp。按语义选文本样式 |
| 形状 | `PandoraShapes` 提供 8、12、16、20 dp 圆角，弹窗和底部面板顶部 24 dp，胶囊用 50% 圆角 |
| 交互 | 常规按钮高 48 dp，紧凑按钮 40 dp，标签按钮 32 dp。视觉高度和触控范围分别检查，触控目标 48 dp |
| 搜索与录入 | 共用搜索框 40 dp，普通文本域最小高度 56 dp。搜索与长表单分开处理 |
| 图标与头像 | 常规图标 24 dp、小图标 16 dp。远程头像缺失或失败时使用姓名占位，执行人名称取执行关系 |

## 组件和反馈

- **页面骨架**。沿用 `PandoraTopBar`、`PandoraPageTitle`、`PandoraTabRow` 和面板组件。横屏汇总、长列表与输入法弹出时检查安全区、滚动和主要操作是否可达。
- **筛选**。客户、合同、任务接收人和下属日志使用统一搜索样式。`PandoraChoiceChip` 表示可选条件，`PandoraStatusChip` 表示状态，`PandoraTagChip` 表示业务标签。连续输入和异步返回时保留焦点，中文联想期间避免重建输入框。
- **操作**。`PandoraButton` 支持 Primary、Secondary、Outline、Text、Destructive、DestructiveFilled。破坏性操作使用明确动词和确认框，提交期间禁用重复点击，失败保留输入并提供重试。
- **浮层**。使用 `PandoraAlertDialog`、`PandoraDialog`、`PandoraBottomSheet` 与 `PandoraDropdownMenu`。先关闭最上层，返回后保持原筛选和列表上下文。
- **状态**。待审批、驳回、待验收与已完成都要有文本。任务进度和验收结果分开显示。业务标签颜色来自数据，使用共用前景色计算。插画层不能遮挡正文或按钮。

## 回归检查

用基础与插画主题分别检查小屏、横屏、长姓名、大字号和键盘遮挡。覆盖空数据、网络失败、无权限、执行中与已完成。历史审计中的颜色计数和截图只对应当时版本，当前检查步骤见[系统测试报告](testing/README.md)。
