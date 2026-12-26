# 变更与实现对照

[OpenSpec 工作流](README.md) · [本地测试结果](../testing/README.md)

范围为 `ea35e92` 当时的 118 个活动变更。PR 列按合入 `dev` 时实际涉及变更目录的差异追溯，多个 PR 从新到旧排列，直接提交单列。任务数来自原清单。验证列结合 PR、任务记录及对应实现说明覆盖范围，未勾选可能与已合入的代码并存。表格不推断云端运行状态。后续结题复核见文末。

## 已归档并同步主规格

| 变更与任务 | 合入依据 | 已勾选 | 实现、验证或保留原因 |
|---|---|---:|---|
| [add-cartoon-themes](../../openspec/changes/archive/2026-12-24-add-cartoon-themes/tasks.md) | [#50](https://github.com/YuzhSong/Pandora6ix/pull/50) | 16/16 | 十二种主题、对比度测试和切换场景 |
| [add-journal-manager-comments](../../openspec/changes/archive/2026-12-24-add-journal-manager-comments/tasks.md) | [#50](https://github.com/YuzhSong/Pandora6ix/pull/50) | 9/9 | 留言集成测试及上级、作者模拟器场景 |
| [allow-task-assignment-to-all-staff](../../openspec/changes/archive/2026-12-24-allow-task-assignment-to-all-staff/tasks.md) | [#60](https://github.com/YuzhSong/Pandora6ix/pull/60) | 10/10 | 全企业派发、自派、跨级与禁用账号专项 |
| [android-customer-tag-filter](../../openspec/changes/archive/2026-12-24-android-customer-tag-filter/tasks.md) | [#97](https://github.com/YuzhSong/Pandora6ix/pull/97) | 3/3 | 客户通讯录索引、筛选与模拟器交互 |
| [clarify-web-organization-tree](../../openspec/changes/archive/2026-12-24-clarify-web-organization-tree/tasks.md) | [#104](https://github.com/YuzhSong/Pandora6ix/pull/104) | 4/4 | 组织树、双栏目录和详情经浏览器核对 |
| [classify-crm-operation-logs](../../openspec/changes/archive/2026-12-24-classify-crm-operation-logs/tasks.md) | [#70](https://github.com/YuzhSong/Pandora6ix/pull/70) | 2/2 | 客户与合同审计分类、筛选和导出 |
| [enforce-single-organization-leader](../../openspec/changes/archive/2026-12-24-enforce-single-organization-leader/tasks.md) | [#61](https://github.com/YuzhSong/Pandora6ix/pull/61) | 6/6 | 单一负责人、组织归属与交接专项及 Web 联调 |
| [fix-task-end-and-executor-names](../../openspec/changes/archive/2026-12-24-fix-task-end-and-executor-names/tasks.md) | [#50](https://github.com/YuzhSong/Pandora6ix/pull/50) | 4/4 | 任务结束时刻联动单测及汇总执行人显示 |
| [fix-web-personnel-entry-feedback](../../openspec/changes/archive/2026-12-24-fix-web-personnel-entry-feedback/tasks.md) | [#70](https://github.com/YuzhSong/Pandora6ix/pull/70) | 4/4 | 人员保存回读、批量错误和组织路径回归 |
| [fix-web-personnel-validation](../../openspec/changes/archive/2026-12-24-fix-web-personnel-validation/tasks.md) | [#61](https://github.com/YuzhSong/Pandora6ix/pull/61) | 5/5 | 证件、电话重复与角色显示专项 |
| [fix-web-stale-session-response](../../openspec/changes/archive/2026-12-24-fix-web-stale-session-response/tasks.md) | [#72](https://github.com/YuzhSong/Pandora6ix/pull/72) | 2/2 | 旧令牌 401 回归及会话隔离 |
| [measure-calendar-performance](../../openspec/changes/archive/2026-12-24-measure-calendar-performance/tasks.md) | [#84](https://github.com/YuzhSong/Pandora6ix/pull/84) | 4/4 | 可复现的回环负载与完整分页数据 |
| [polish-web-contract-intake](../../openspec/changes/archive/2026-12-24-polish-web-contract-intake/tasks.md) | [#105](https://github.com/YuzhSong/Pandora6ix/pull/105)、[#104](https://github.com/YuzhSong/Pandora6ix/pull/104) | 3/3 | 电子合同解析、数值月薪和页面回归 |
| [restore-crm-order-savings](../../openspec/changes/archive/2026-12-24-restore-crm-order-savings/tasks.md) | [#105](https://github.com/YuzhSong/Pandora6ix/pull/105)、[#104](https://github.com/YuzhSong/Pandora6ix/pull/104) | 3/3 | V38、手工及 Excel 录单、预检与周期汇总 |
| [simplify-customer-membership](../../openspec/changes/archive/2026-12-24-simplify-customer-membership/tasks.md) | [#92](https://github.com/YuzhSong/Pandora6ix/pull/92) | 6/6 | 会员标识、电话校验及历史迁移回归 · [验证](../../openspec/changes/archive/2026-12-24-simplify-customer-membership/validation.md) |
| [sort-directory-members-by-business-role](../../openspec/changes/archive/2026-12-24-sort-directory-members-by-business-role/tasks.md) | [#107](https://github.com/YuzhSong/Pandora6ix/pull/107) | 4/4 | 排序、分页和多角色 Web 单测及页面复查 |
| [speed-up-backend-tests](../../openspec/changes/archive/2026-12-24-speed-up-backend-tests/tasks.md) | [#82](https://github.com/YuzhSong/Pandora6ix/pull/82) | 4/4 | 隔离测试成本、工作流路径和发布器验证 |
| [stabilize-android-session-restore](../../openspec/changes/archive/2026-12-24-stabilize-android-session-restore/tasks.md) | [#53](https://github.com/YuzhSong/Pandora6ix/pull/53) | 4/4 | 启动会话恢复、账号状态及连续导航验证 |
| [verify-high-priority-nfr](../../openspec/changes/archive/2026-12-24-verify-high-priority-nfr/tasks.md) | [#84](https://github.com/YuzhSong/Pandora6ix/pull/84) | 6/6 | 非功能证据与复现工具，保留失败基线 |

## 仍有未勾选任务

| 变更与任务 | 合入依据 | 已勾选 | 实现、验证或保留原因 |
|---|---|---:|---|
| [add-android-ai-explorer](../../openspec/changes/add-android-ai-explorer/tasks.md) | [#58](https://github.com/YuzhSong/Pandora6ix/pull/58)、[#49](https://github.com/YuzhSong/Pandora6ix/pull/49) | 25/26 | 五项入口与兜底已接入，待云端逐项验证 |
| [add-cross-day-task-scheduling](../../openspec/changes/add-cross-day-task-scheduling/tasks.md) | [#18](https://github.com/YuzhSong/Pandora6ix/pull/18)、[#17](https://github.com/YuzhSong/Pandora6ix/pull/17) | 14/16 | 支持跨日定时，待真机分段与历史 Q-04 核对 |
| [add-notification-backend](../../openspec/changes/add-notification-backend/tasks.md) | [#17](https://github.com/YuzhSong/Pandora6ix/pull/17) | 10/11 | 通知列表已提供，核销 Android 对接任务前需回查消费路径 |
| [add-notification-reminders-android](../../openspec/changes/add-notification-reminders-android/tasks.md) | [#28](https://github.com/YuzhSong/Pandora6ix/pull/28)、[#17](https://github.com/YuzhSong/Pandora6ix/pull/17) | 12/15 | 前台读取和设备注册已存在，待核对后台送达与旧本地方案 |
| [add-review-result-badges](../../openspec/changes/add-review-result-badges/tasks.md) | [#39](https://github.com/YuzhSong/Pandora6ix/pull/39) | 3/4 | 结果标识已合并，待补场景回归记录 |
| [add-task-deadline-validation](../../openspec/changes/add-task-deadline-validation/tasks.md) | [#17](https://github.com/YuzhSong/Pandora6ix/pull/17) | 8/9 | 截止校验待真机边界与公司时间复核 |
| [add-theme-and-review-time-polish](../../openspec/changes/add-theme-and-review-time-polish/tasks.md) | [#17](https://github.com/YuzhSong/Pandora6ix/pull/17) | 8/9 | 主题数已扩展，旧五主题验收范围需调整 |
| [add-user-avatar](../../openspec/changes/add-user-avatar/tasks.md) | [#25](https://github.com/YuzhSong/Pandora6ix/pull/25) | 14/15 | 头像接口及组件存在，待两账号设备验证 |
| [align-android-crm-task-assignment](../../openspec/changes/align-android-crm-task-assignment/tasks.md) | [#87](https://github.com/YuzhSong/Pandora6ix/pull/87) | 21/22 | 客户任务分配已被独立联系人取代，旧错误路径未验 · [验证](../../openspec/changes/align-android-crm-task-assignment/validation.md) |
| [align-crm-order-import-and-followups](../../openspec/changes/align-crm-order-import-and-followups/tasks.md) | [#100](https://github.com/YuzhSong/Pandora6ix/pull/100)、[#99](https://github.com/YuzhSong/Pandora6ix/pull/99) | 10/19 | 订单与跟进部分合入，独立跟进任务、样表和跨端联调仍开放 |
| [android-backend-integration](../../openspec/changes/android-backend-integration/tasks.md) | [#13](https://github.com/YuzhSong/Pandora6ix/pull/13) | 20/29 | 多仓库适配已合入，旧账号切换和完整设备流程未核销 |
| [android-background-push-notifications](../../openspec/changes/android-background-push-notifications/tasks.md) | [#40](https://github.com/YuzhSong/Pandora6ix/pull/40)、[#38](https://github.com/YuzhSong/Pandora6ix/pull/38)、[#33](https://github.com/YuzhSong/Pandora6ix/pull/33) | 14/17 | 推送表、SDK 与设备接口已有，注册移除和送达待联调 |
| [android-home-redesign](../../openspec/changes/android-home-redesign/tasks.md) | [#52](https://github.com/YuzhSong/Pandora6ix/pull/52) | 8/9 | 底栏已更名，待首页组合场景实机验证 |
| [calendar-scope-all-views](../../openspec/changes/calendar-scope-all-views/tasks.md) | [#37](https://github.com/YuzhSong/Pandora6ix/pull/37) | 3/4 | 日周月范围切换需验证非本人分页及年视图 |
| [crm-customer-multi-contact-and-ui](../../openspec/changes/crm-customer-multi-contact-and-ui/tasks.md) | [#98](https://github.com/YuzhSong/Pandora6ix/pull/98) | 0/21 | V33 及多联系人已合并，原清单未勾，逐项复核权限和界面 |
| [day-view-parallel-tasks](../../openspec/changes/day-view-parallel-tasks/tasks.md) | [#42](https://github.com/YuzhSong/Pandora6ix/pull/42) | 2/3 | 日视图并行布局待专项验收 · [验证](../../openspec/changes/day-view-parallel-tasks/validation.md) |
| [fix-calendar-distant-date-navigation](../../openspec/changes/fix-calendar-distant-date-navigation/tasks.md) | [#39](https://github.com/YuzhSong/Pandora6ix/pull/39) | 9/11 | 远日期导航已优化，待选日和周期回归 · [验证](../../openspec/changes/fix-calendar-distant-date-navigation/validation.md) |
| [fix-calendar-filter-tag-overflow](../../openspec/changes/fix-calendar-filter-tag-overflow/tasks.md) | [#37](https://github.com/YuzhSong/Pandora6ix/pull/37) | 2/3 | 标签溢出待小屏筛选检查 |
| [fix-deployment-crm-migration-isolation](../../openspec/changes/fix-deployment-crm-migration-isolation/tasks.md) | [直接提交 2ce9a66](https://github.com/YuzhSong/Pandora6ix/commit/2ce9a66) | 4/5 | 控制器与迁移隔离已实现，原发布验证任务未核销 · [验证](../../openspec/changes/fix-deployment-crm-migration-isolation/validation.md) |
| [fix-journal-editor-tag-scroll](../../openspec/changes/fix-journal-editor-tag-scroll/tasks.md) | [#39](https://github.com/YuzhSong/Pandora6ix/pull/39) | 6/10 | 标签滚动待键盘、小屏与发布验证 |
| [fix-web-login-and-team-transfer](../../openspec/changes/fix-web-login-and-team-transfer/tasks.md) | [#31](https://github.com/YuzhSong/Pandora6ix/pull/31) | 6/7 | 登录及调动行为已有，待核对原跨组用例 · [验证](../../openspec/changes/fix-web-login-and-team-transfer/validation.md) |
| [founder-task-auto-approval](../../openspec/changes/founder-task-auto-approval/tasks.md) | [#29](https://github.com/YuzhSong/Pandora6ix/pull/29) | 0/3 | 创始人直接生效已有回归，原任务与现行主规范重复 |
| [implement-database-operation-audit](../../openspec/changes/implement-database-operation-audit/tasks.md) | [#32](https://github.com/YuzhSong/Pandora6ix/pull/32)、[#27](https://github.com/YuzhSong/Pandora6ix/pull/27) | 4/7 | 操作日志落库，历史审计投影与清单需核对 |
| [journal-created-day-editing](../../openspec/changes/journal-created-day-editing/tasks.md) | [#28](https://github.com/YuzhSong/Pandora6ix/pull/28) | 13/14 | 创建日方案与当前滚动 24 小时不同 |
| [journal-edit-window](../../openspec/changes/journal-edit-window/tasks.md) | [#14](https://github.com/YuzhSong/Pandora6ix/pull/14)、[#13](https://github.com/YuzhSong/Pandora6ix/pull/13) | 14/15 | 旧编辑窗口与当前发布时间规则需核对 |
| [limit-home-company-events-to-ten](../../openspec/changes/limit-home-company-events-to-ten/tasks.md) | [#60](https://github.com/YuzhSong/Pandora6ix/pull/60) | 3/4 | 首页公司事项截断待实机复核，接口仍分页 |
| [login-and-audit-history-contracts](../../openspec/changes/login-and-audit-history-contracts/tasks.md) | [#32](https://github.com/YuzhSong/Pandora6ix/pull/32) | 0/7 | 账号标识与历史快照已存在，原验证项目未勾 |
| [mark-overdue-tasks](../../openspec/changes/mark-overdue-tasks/tasks.md) | [#55](https://github.com/YuzhSong/Pandora6ix/pull/55) | 8/9 | 逾期标识与提醒已合入，待专项验证 |
| [membership-expiry-date-picker](../../openspec/changes/membership-expiry-date-picker/tasks.md) | [#91](https://github.com/YuzhSong/Pandora6ix/pull/91) | 0/4 | 到期日选择器待核对设备交互及任务状态 |
| [plan-crm-membership-and-contracts](../../openspec/changes/plan-crm-membership-and-contracts/tasks.md) | [#94](https://github.com/YuzhSong/Pandora6ix/pull/94) | 2/7 | 周期部分落地，短信、权益与合同提醒方案未闭环 |
| [polish-android-crm-interface](../../openspec/changes/polish-android-crm-interface/tasks.md) | [#88](https://github.com/YuzhSong/Pandora6ix/pull/88) | 5/6 | 界面已调整，待隔离 QA 全主题、小屏与大字验证 · [验证](../../openspec/changes/polish-android-crm-interface/validation.md) |
| [polish-customer-detail-interactions](../../openspec/changes/polish-customer-detail-interactions/tasks.md) | [#91](https://github.com/YuzhSong/Pandora6ix/pull/91) | 0/6 | 详情已多轮修改，原时间轴筛选规则失效 |
| [polish-home-and-journal-uis](../../openspec/changes/polish-home-and-journal-uis/tasks.md) | [#28](https://github.com/YuzhSong/Pandora6ix/pull/28) | 14/15 | 首页和日志交互待真机核对 |
| [polish-personal-and-journal-uis](../../openspec/changes/polish-personal-and-journal-uis/tasks.md) | [#28](https://github.com/YuzhSong/Pandora6ix/pull/28) | 9/10 | 个人事项及输入法联动待真机核对 |
| [polish-review-detail-actors](../../openspec/changes/polish-review-detail-actors/tasks.md) | [#25](https://github.com/YuzhSong/Pandora6ix/pull/25) | 16/17 | 审核参与人信息与分区待实机核对 |
| [preserve-review-list-position](../../openspec/changes/preserve-review-list-position/tasks.md) | [#39](https://github.com/YuzhSong/Pandora6ix/pull/39) | 5/8 | 需补列表滚动和切换账号恢复验证 |
| [refine-android-crm-spring-layout](../../openspec/changes/refine-android-crm-spring-layout/tasks.md) | [#106](https://github.com/YuzhSong/Pandora6ix/pull/106) | 7/9 | 春日主题、正式应用及不同字号待验证 |
| [refine-android-customer-assignment](../../openspec/changes/refine-android-customer-assignment/tasks.md) | [#88](https://github.com/YuzhSong/Pandora6ix/pull/88) | 10/11 | 客户分配入口后续更改，原状态与真机验证需复核 · [验证](../../openspec/changes/refine-android-customer-assignment/validation.md) |
| [rework-company-summary-contacts](../../openspec/changes/rework-company-summary-contacts/tasks.md) | [#106](https://github.com/YuzhSong/Pandora6ix/pull/106)、[#54](https://github.com/YuzhSong/Pandora6ix/pull/54) | 13/14 | 公司页、通讯录和下属日志组合截图待补 |
| [series-approval-and-edit-scope](../../openspec/changes/series-approval-and-edit-scope/tasks.md) | [#42](https://github.com/YuzhSong/Pandora6ix/pull/42) | 0/5 | 范围接口和审核逻辑存在，系列边界与回滚任务未核销 |
| [stagger-week-overlapping-tasks](../../openspec/changes/stagger-week-overlapping-tasks/tasks.md) | [#39](https://github.com/YuzhSong/Pandora6ix/pull/39) | 10/11 | 周视图重叠布局待专项验证 |
| [support-scheduled-home-todos](../../openspec/changes/support-scheduled-home-todos/tasks.md) | [#64](https://github.com/YuzhSong/Pandora6ix/pull/64)、[#59](https://github.com/YuzhSong/Pandora6ix/pull/59) | 12/14 | 跨日与预填已实现，需整合持久化及原设备任务 |
| [task-completion-approval](../../openspec/changes/task-completion-approval/tasks.md) | [#52](https://github.com/YuzhSong/Pandora6ix/pull/52) | 14/15 | 完成验收已实现，待真机及共享状态联合验证 |
| [week-view-task-stacks](../../openspec/changes/week-view-task-stacks/tasks.md) | [#42](https://github.com/YuzhSong/Pandora6ix/pull/42) | 2/3 | 任务堆叠待专项编译及交互记录核对 · [验证](../../openspec/changes/week-view-task-stacks/validation.md) |

## 清单已勾完，保留待复核

| 变更与任务 | 合入依据 | 已勾选 | 实现、验证或保留原因 |
|---|---|---:|---|
| [add-android-employment-contracts](../../openspec/changes/add-android-employment-contracts/tasks.md) | [#76](https://github.com/YuzhSong/Pandora6ix/pull/76)、[#75](https://github.com/YuzhSong/Pandora6ix/pull/75)、[#74](https://github.com/YuzhSong/Pandora6ix/pull/74) | 7/7 | 移动合同目录、附件及范围专项已合入，待真机复核 |
| [add-app-crm-operations](../../openspec/changes/add-app-crm-operations/tasks.md) | [#68](https://github.com/YuzhSong/Pandora6ix/pull/68) | 4/4 | 客户与活动接口有专项，原负责人权限已改为多联系人授权 |
| [add-crm-customer-import](../../openspec/changes/add-crm-customer-import/tasks.md) | [#68](https://github.com/YuzhSong/Pandora6ix/pull/68) | 6/6 | 导入及 V17 升级有专项，原分配方式已变，待脱敏样表 |
| [add-crm-import-verification](../../openspec/changes/add-crm-import-verification/tasks.md) | [#68](https://github.com/YuzhSong/Pandora6ix/pull/68) | 3/3 | 查重与分页有专项，需按当前来源编号和商城编号分开复核 |
| [add-crm-manual-entry](../../openspec/changes/add-crm-manual-entry/tasks.md) | [#70](https://github.com/YuzhSong/Pandora6ix/pull/70) | 3/3 | 旧 Web 手录与当前创始人建档入口需区分 |
| [add-phase2-crm](../../openspec/changes/add-phase2-crm/tasks.md) | [#65](https://github.com/YuzhSong/Pandora6ix/pull/65) | 10/10 | 历史 dev2 的独立客户、业务、会员模型不等同于默认配置 |
| [align-daily-items-month-layout](../../openspec/changes/align-daily-items-month-layout/tasks.md) | [#53](https://github.com/YuzhSong/Pandora6ix/pull/53) | 4/4 | 月历布局有静态边界检查，待实机溢出验证 |
| [android-foreground-notification-prompts](../../openspec/changes/android-foreground-notification-prompts/tasks.md) | [#43](https://github.com/YuzhSong/Pandora6ix/pull/43) | 6/6 | 前台提示已编译及单测，设备通知权限与渠道待核对 |
| [android-user-profile](../../openspec/changes/android-user-profile/tasks.md) | [#78](https://github.com/YuzhSong/Pandora6ix/pull/78) | 3/3 | 早期空态已由实际客户目录替代 |
| [archive-contracts-before-account](../../openspec/changes/archive-contracts-before-account/tasks.md) | [#79](https://github.com/YuzhSong/Pandora6ix/pull/79) | 23/23 | 先建合同后绑人已受联合建档限制 |
| [assign-crm-customer-owners](../../openspec/changes/assign-crm-customer-owners/tasks.md) | [#73](https://github.com/YuzhSong/Pandora6ix/pull/73)、[#70](https://github.com/YuzhSong/Pandora6ix/pull/70) | 4/4 | 单负责人录入分配与独立多联系人规则冲突 |
| [consolidate-crm-navigation](../../openspec/changes/consolidate-crm-navigation/tasks.md) | [#70](https://github.com/YuzhSong/Pandora6ix/pull/70) | 2/2 | 旧 CRM 导航已被客户列表及订单入口调整 |
| [contracts-only-through-personnel](../../openspec/changes/contracts-only-through-personnel/tasks.md) | [#83](https://github.com/YuzhSong/Pandora6ix/pull/83) | 4/4 | 联合建档有接口回归，历史附件替换任务需独立运维证据 |
| [correct-journal-created-date](../../openspec/changes/correct-journal-created-date/tasks.md) | [#42](https://github.com/YuzhSong/Pandora6ix/pull/42) | 2/2 | 日期显示已实现，设备时区与未知时间未验 · [验证](../../openspec/changes/correct-journal-created-date/validation.md) |
| [crm-customer-service-workspace](../../openspec/changes/crm-customer-service-workspace/tasks.md) | [#86](https://github.com/YuzhSong/Pandora6ix/pull/86)、[#85](https://github.com/YuzhSong/Pandora6ix/pull/85) | 53/53 | 服务记录与计划已实现，旧七页布局及计划新建入口已调整 · [验证](../../openspec/changes/crm-customer-service-workspace/validation.md) |
| [edit-web-contract-employee](../../openspec/changes/edit-web-contract-employee/tasks.md) | [#70](https://github.com/YuzhSong/Pandora6ix/pull/70) | 3/3 | 换绑员工方案与现行维护约束冲突 |
| [enable-web-employment-contracts](../../openspec/changes/enable-web-employment-contracts/tasks.md) | [#70](https://github.com/YuzhSong/Pandora6ix/pull/70) | 3/3 | 涉及旧独立新增入口，需拆分仍有效的查询约束 |
| [enrich-crm-import-profiles](../../openspec/changes/enrich-crm-import-profiles/tasks.md) | [#70](https://github.com/YuzhSong/Pandora6ix/pull/70) | 3/3 | 资料扩展有迁移专项，会员字段及授权后续更改 |
| [fix-android-notification-baseline](../../openspec/changes/fix-android-notification-baseline/tasks.md) | [#72](https://github.com/YuzhSong/Pandora6ix/pull/72) | 2/2 | 首次成功轮询建基线，未复测真机断网 |
| [fix-contact-journal-work-date](../../openspec/changes/fix-contact-journal-work-date/tasks.md) | [直接提交 60bbe20](https://github.com/YuzhSong/Pandora6ix/commit/60bbe20) | 2/2 | 已有日期区分，直接提交未定位独立 PR，设备未验 |
| [fix-current-personnel-role](../../openspec/changes/fix-current-personnel-role/tasks.md) | [#65](https://github.com/YuzhSong/Pandora6ix/pull/65) | 3/3 | 角色显示有修复，原验证缺专项自动化 |
| [fix-customer-search-pagination](../../openspec/changes/fix-customer-search-pagination/tasks.md) | [#92](https://github.com/YuzhSong/Pandora6ix/pull/92) | 4/4 | 分页专项通过，焦点设备用例未执行 · [验证](../../openspec/changes/fix-customer-search-pagination/validation.md) |
| [fix-envelope-detail-return](../../openspec/changes/fix-envelope-detail-return/tasks.md) | [#53](https://github.com/YuzhSong/Pandora6ix/pull/53) | 2/2 | 列表返回路径已静态检查，待设备复现 |
| [fix-journal-cursor-crash](../../openspec/changes/fix-journal-cursor-crash/tasks.md) | [#42](https://github.com/YuzhSong/Pandora6ix/pull/42) | 3/3 | 光标安全修复已合入，需复核原设备崩溃路径 · [验证](../../openspec/changes/fix-journal-cursor-crash/validation.md) |
| [fix-web-personnel-history](../../openspec/changes/fix-web-personnel-history/tasks.md) | [#45](https://github.com/YuzhSong/Pandora6ix/pull/45) | 9/9 | 旧组织手选流程与当前人员约束需对照 · [验证](../../openspec/changes/fix-web-personnel-history/validation.md) |
| [founder-customer-information-control](../../openspec/changes/founder-customer-information-control/tasks.md) | [#83](https://github.com/YuzhSong/Pandora6ix/pull/83) | 9/9 | 字段裁剪已有专项，单负责人模型后续改为多联系人 · [验证](../../openspec/changes/founder-customer-information-control/validation.md) |
| [group-crm-customers-by-department](../../openspec/changes/group-crm-customers-by-department/tasks.md) | [#73](https://github.com/YuzhSong/Pandora6ix/pull/73)、[#70](https://github.com/YuzhSong/Pandora6ix/pull/70) | 4/4 | 部门分组已实现，负责人归属的旧推导需重核 |
| [group-web-employment-contracts](../../openspec/changes/group-web-employment-contracts/tasks.md) | [#73](https://github.com/YuzhSong/Pandora6ix/pull/73)、[#70](https://github.com/YuzhSong/Pandora6ix/pull/70) | 3/3 | 部门合同筛选有回归，与 phase2-crm 旧模型有关联 |
| [hide-completed-home-board-tasks](../../openspec/changes/hide-completed-home-board-tasks/tasks.md) | [#53](https://github.com/YuzhSong/Pandora6ix/pull/53) | 3/3 | 看板隐藏完成项，需与共享验收状态一起核对 |
| [hide-rejected-tasks-outside-reviews](../../openspec/changes/hide-rejected-tasks-outside-reviews/tasks.md) | [直接提交 29f702f](https://github.com/YuzhSong/Pandora6ix/commit/29f702f) | 3/3 | 驳回展示主规格与直接提交差异待处理 |
| [improve-android-customer-contract-workflows](../../openspec/changes/improve-android-customer-contract-workflows/tasks.md) | [#106](https://github.com/YuzhSong/Pandora6ix/pull/106)、[#89](https://github.com/YuzhSong/Pandora6ix/pull/89) | 8/8 | 移动客户和合同交互已演进，需补新版界面实测 |
| [improve-home-event-detail-typography](../../openspec/changes/improve-home-event-detail-typography/tasks.md) | [#53](https://github.com/YuzhSong/Pandora6ix/pull/53) | 2/2 | 事项详情排版有改动，原视觉验证需复核 |
| [improve-summary-landscape-layout](../../openspec/changes/improve-summary-landscape-layout/tasks.md) | [#57](https://github.com/YuzhSong/Pandora6ix/pull/57) | 4/4 | 横屏汇总布局待核对最新表格与旋转状态 |
| [improve-web-contract-attachments](../../openspec/changes/improve-web-contract-attachments/tasks.md) | [#73](https://github.com/YuzhSong/Pandora6ix/pull/73)、[#70](https://github.com/YuzhSong/Pandora6ix/pull/70) | 8/8 | PDF 预览已有验证，关联的合同归属与格式已变 |
| [improve-web-personnel-workflows](../../openspec/changes/improve-web-personnel-workflows/tasks.md) | [#41](https://github.com/YuzhSong/Pandora6ix/pull/41) | 9/9 | 人员与凭据流程多次调整，需整合新约束和展示要求 · [验证](../../openspec/changes/improve-web-personnel-workflows/validation.md) |
| [improve-year-grid-scroll-performance](../../openspec/changes/improve-year-grid-scroll-performance/tasks.md) | [#53](https://github.com/YuzhSong/Pandora6ix/pull/53) | 3/3 | 年视图优化有实现，待性能与滚动场景复核 |
| [prefill-journal-from-daily-items](../../openspec/changes/prefill-journal-from-daily-items/tasks.md) | [#53](https://github.com/YuzhSong/Pandora6ix/pull/53) | 4/4 | 预填已扩展为跨日覆盖，旧限定需合并 |
| [recurring-task-schedules](../../openspec/changes/recurring-task-schedules/tasks.md) | [#42](https://github.com/YuzhSong/Pandora6ix/pull/42) | 5/5 | 重复日期有单测，系列审批与设备视图需联合核对 · [验证](../../openspec/changes/recurring-task-schedules/validation.md) |
| [redesign-web-crm-service-desk](../../openspec/changes/redesign-web-crm-service-desk/tasks.md) | [#95](https://github.com/YuzhSong/Pandora6ix/pull/95) | 6/6 | 活动奖励已实现，旧管理台入口与订单批量追加需复核 |
| [refine-android-task-summary](../../openspec/changes/refine-android-task-summary/tasks.md) | [#58](https://github.com/YuzhSong/Pandora6ix/pull/58) | 4/4 | 汇总样式已合入，需与成员月历及状态规则一起核对 |
| [refine-repeat-and-full-day-display](../../openspec/changes/refine-repeat-and-full-day-display/tasks.md) | [#42](https://github.com/YuzhSong/Pandora6ix/pull/42) | 3/3 | 全天及重复展示已有实现，设备验证不足 · [验证](../../openspec/changes/refine-repeat-and-full-day-display/validation.md) |
| [remove-android-customer-detail-filter](../../openspec/changes/remove-android-customer-detail-filter/tasks.md) | [#101](https://github.com/YuzhSong/Pandora6ix/pull/101) | 3/3 | 重复筛选已移除，设备断言未实际运行 · [验证](../../openspec/changes/remove-android-customer-detail-filter/validation.md) |
| [render-journal-markdown-optional-tags](../../openspec/changes/render-journal-markdown-optional-tags/tasks.md) | [直接提交 4b3053c](https://github.com/YuzhSong/Pandora6ix/commit/4b3053c) | 8/8 | Markdown 展示和标签可选已实现，直接提交未定位独立 PR |
| [seed-crm-showcase-data](../../openspec/changes/seed-crm-showcase-data/tasks.md) | [#70](https://github.com/YuzhSong/Pandora6ix/pull/70) | 2/2 | 演示脚本存在，未在当前版本复核重放与隔离 |
| [separate-customer-allocation-from-tasks](../../openspec/changes/separate-customer-allocation-from-tasks/tasks.md) | [#90](https://github.com/YuzhSong/Pandora6ix/pull/90) | 13/13 | 独立分配已生效，待手机验证及多人授权场景 · [验证](../../openspec/changes/separate-customer-allocation-from-tasks/validation.md) |
| [show-member-task-month-view](../../openspec/changes/show-member-task-month-view/tasks.md) | [#63](https://github.com/YuzhSong/Pandora6ix/pull/63) | 3/3 | 成员月历已有，编辑权限交互待核对 |
| [simplify-personnel-creation](../../openspec/changes/simplify-personnel-creation/tasks.md) | [#45](https://github.com/YuzhSong/Pandora6ix/pull/45)、[#31](https://github.com/YuzhSong/Pandora6ix/pull/31) | 4/4 | 表单有简化，需与后续组织校验共同审查 · [验证](../../openspec/changes/simplify-personnel-creation/validation.md) |
| [simplify-web-crm-timeline](../../openspec/changes/simplify-web-crm-timeline/tasks.md) | [#94](https://github.com/YuzhSong/Pandora6ix/pull/94) | 3/3 | 旧计划维护组件未挂载到当前双入口，需核对规则是否废止 |
| [sort-task-recipients-by-role](../../openspec/changes/sort-task-recipients-by-role/tasks.md) | [#67](https://github.com/YuzhSong/Pandora6ix/pull/67) | 3/3 | 候选职级已返回，原 PR 未跑专项自动化 |
| [streamline-crm-bulk-entry](../../openspec/changes/streamline-crm-bulk-entry/tasks.md) | [#70](https://github.com/YuzhSong/Pandora6ix/pull/70) | 5/5 | 旧批量录入及负责人入口与新建档分配规则不一致 |
| [transient-log-edit-notice](../../openspec/changes/transient-log-edit-notice/tasks.md) | [#42](https://github.com/YuzhSong/Pandora6ix/pull/42) | 2/2 | 编辑提示已实现，未完成设备交互验证 · [验证](../../openspec/changes/transient-log-edit-notice/validation.md) |
| [unify-android-ui-design-system](../../openspec/changes/unify-android-ui-design-system/tasks.md) | [#106](https://github.com/YuzhSong/Pandora6ix/pull/106)、[#49](https://github.com/YuzhSong/Pandora6ix/pull/49) | 23/23 | 组件统一和 40 dp 搜索已合入，大字号与无障碍仍待核对 |
| [unify-task-completion-state](../../openspec/changes/unify-task-completion-state/tasks.md) | [#53](https://github.com/YuzhSong/Pandora6ix/pull/53) | 8/8 | V17 与并发回归已有，待双账号通知和全员刷新联调 |
| [week-all-day-bars](../../openspec/changes/week-all-day-bars/tasks.md) | [#42](https://github.com/YuzhSong/Pandora6ix/pull/42) | 3/3 | 周视图全天条有实现，设备布局未验 · [验证](../../openspec/changes/week-all-day-bars/validation.md) |
| [word-contract-preview](../../openspec/changes/word-contract-preview/tasks.md) | [#83](https://github.com/YuzhSong/Pandora6ix/pull/83) | 4/4 | DOCX 预览有证据，旧 DOC 排版和替换刷新仍待核对 · [验证](../../openspec/changes/word-contract-preview/validation.md) |

## 12 月 26 日结题复核

复核 `0e7a7c8`（PR #111）集成基线。以下六项是在前次 `ea35e92` 对照表基础上新增的变更，其中五项具备归档条件，并通过 OpenSpec CLI 同步主规格。前次已审查的 99 个活动变更未获得新的逐项验证或替代关系证据，保持原状态，不以结题为由关闭。最终 100 个活动变更（45 个含未勾任务、55 个待核对历史规则或设备验证），92 个归档目录。

| 变更 | 合入依据 | 状态 | 归档或保留理由 |
|---|---|---|---|
| [publish-developer-documentation](../../openspec/changes/archive/2026-12-26-publish-developer-documentation/tasks.md) | [#108](https://github.com/YuzhSong/Pandora6ix/pull/108) | 7/7 · 归档 | 文档索引、V1.4 需求与分版本测试证据已合入；同步当前文档布局 |
| [restrict-crm-to-personal-customers](../../openspec/changes/archive/2026-12-26-restrict-crm-to-personal-customers/tasks.md) | [#109](https://github.com/YuzhSong/Pandora6ix/pull/109) | 5/5 · 归档 | 三端个人客户规则、备份与用户确认的云端清理均完成 · [发布验证](../../openspec/changes/archive/2026-12-26-restrict-crm-to-personal-customers/validation.md) |
| [enforce-customer-contact-uniqueness](../../openspec/changes/archive/2026-12-26-enforce-customer-contact-uniqueness/tasks.md) | [#109](https://github.com/YuzhSong/Pandora6ix/pull/109) | 3/3 · 归档 | 三端构建及专项回归、存量冲突核查与迁移 |
| [align-customer-order-access](../../openspec/changes/archive/2026-12-26-align-customer-order-access/tasks.md) | [#109](https://github.com/YuzhSong/Pandora6ix/pull/109) | 4/4 · 归档 | 客户订单授权、目录位置、旧权限及专项回归 |
| [show-task-approval-changes](../../openspec/changes/archive/2026-12-26-show-task-approval-changes/tasks.md) | [#110](https://github.com/YuzhSong/Pandora6ix/pull/110) | 3/3 · 归档 | 审批快照及 Android 差异单测通过；未执行完整 APK 或真机测试，不将归档视为设备验收 |
| [import-mall-savings-from-excel](../../openspec/changes/import-mall-savings-from-excel/tasks.md) | [#111](https://github.com/YuzhSong/Pandora6ix/pull/111) | 3/4 · 保留 | 导入与幂等专项已通过；原始 Excel 和部署后端到端实测未核销 |
