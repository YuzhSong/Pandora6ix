# Pandora 文档索引

- [当前 Web CRM 客户服务设计](CRM_SERVICE_WORKSPACE.md)：当前模式的客户跟进、业务时间轴、授权与页面方案；dev2 为废弃历史版本。

## 非功能需求与测试资料

- [非功能需求与测试记录](NON_FUNCTIONAL_REQUIREMENTS.md)：全部非功能需求、测试结果与待测边界。
- [性能基线与汇报提纲](testing/performance-2026-12-05/report.md)：不同任务规模的实测数据。
- [高优先级测试证据](testing/nfr-2026-12-05/README.md)：权限、并发、弱网、恢复与稳定性结果。
- [历史中期测试记录](midterm-testing/baseline.md)：尚未完成的历史测试，不代表当前验收通过。
- [测试资料整理说明](testing/TEST_MATERIALS.md)：文件位置、历史修改恢复及基线说明。


2026-10-09：每个主题目录仅保留下表指定的最新主文档，文件名沿用组长确认命名。本次在 backend-syz 同步 dev 后整理，提交 PR 到 dev。

| 文件夹 | 最新主文档 |
|---|---|
| docs/api | [Pandora_接口设计_20261009_V0.1.md](api/Pandora_接口设计_20261009_V0.1.md) |
| docs/architecture | [Pandora_技术架构设计_20261009_V0.2.md](architecture/Pandora_技术架构设计_20261009_V0.2.md) |
| docs/database | [Pandora_数据库设计_20261009_V0.2.md](database/Pandora_数据库设计_20261009_V0.2.md) |
| docs/requirements | [Pandora_产品需求与设计文档_20261009确认修订版_V1.3.md](requirements/Pandora_产品需求与设计文档_20261009确认修订版_V1.3.md) |
| docs/testing | [Pandora_V1.3文档验证_20261009.md](testing/Pandora_V1.3文档验证_20261009.md) |
| docs/meetings | 当前没有会议文档 |

## 阅读顺序与边界

先读完整需求第二章，再评审架构、数据库及接口。需求主文档已包含[附录A：确认修订说明](requirements/Pandora_产品需求与设计文档_20261009确认修订版_V1.3.md#revision-notes)和[附录B：交互与验收设计](requirements/Pandora_产品需求与设计文档_20261009确认修订版_V1.3.md#interaction-acceptance)，不再维护重复的独立文件。

这是一版需求与设计基线，不是上线结果：Android有低保真原型、Web有基础工程、Backend有健康检查；业务API、数据库迁移及V1.3全部功能尚未实施。MySQL仍为候选。验收Planned与消息审核Reserved保持原状态，Q-01～09不得自行补齐。

## 历史与协作

2026-10-13 实现核对记录：[后端接口实现核对与缺口清单](reviews/Pandora_后端接口实现核对与缺口清单_20261013.md)，包含 PR #8/#9 的审查基线、7nfc Web 阻塞清单、需求关联和真实 Spring 探测结果。

- 本次移除10份旧版/重复Markdown；原件与旧草案可从Git基线 `ab32ced` 或更早提交恢复，不在当前目录另建备份副本。
- 最新5份主文档与本索引共6份Markdown；目录及.gitkeep不删除，既有OpenSpec历史记录不改写。
- 整理记录：[consolidate-latest-design-documents](../openspec/changes/archive/2026-10-27-consolidate-latest-design-documents/proposal.md)；业务确认依据：[reconcile-confirmed-requirements-1009](../openspec/changes/archive/2026-10-27-reconcile-confirmed-requirements-1009/proposal.md)。
- 后续业务实现另建OpenSpec并评审。PR由非作者审核；合并并验证后才归档，本次不自动合并dev/main。

## Android UI 审计与规范（2026-10-31）

- [全量审计报告](UI_AUDIT_REPORT.md)：当前代码证据、静态数量与验证边界。
- [Android UI Design System](ANDROID_UI_DESIGN_SYSTEM.md)：后续UI开发的颜色、排版、间距、栅格及组件契约。
- [UI统一化改造路线](UI_REFACTOR_ROADMAP.md)：P0/P1/P2顺序与验收矩阵；2026-11-03 已按 P0–P3 实施。
- [UI统一化改造验收报告](UI_REFACTOR_ACCEPTANCE_REPORT.md)：阶段提交、前后统计、截图验证与人工验收清单。
- [静态数据](ui-audit-data/summary.json)，重建命令：`python docs/tools/android_ui_inventory.py`。

本节是现有业务基线之上的视觉规范；不据此新增业务或改变权限。上文2026-10-09工程状态是历史记录，不代表当前实现状态。
