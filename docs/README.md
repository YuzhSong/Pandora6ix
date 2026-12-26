# Pandora 文档

从[本地启动](../README.md#快速开始)开始，先建立测试企业，再按角色阅读对应流程。默认环境使用同一套企业身份、业务接口和 H2 数据库。标有历史版本的资料用于追溯当时的决策和测试。

## 开发与维护

| 需要了解 | 入口 |
|---|---|
| 产品、角色与业务 | [产品需求与设计文档 V1.4](requirements/README.md) · [Draw.io 插图源文件](requirements/pandora.drawio) · [插图](requirements/figures/) |
| 三端协作和部署 | [技术架构与运行配置](architecture/README.md) · [推送配置](JPush服务器配置指引.md) · [运维手册](../deploy/README.md) |
| API | [初始化及调用示例](api/README.md) · [按模块查端点](api/endpoints.md) · [请求字段](api/requests.md) · [OpenAPI](../backend/openapi.json) |
| 持久化 | [数据库关系图与迁移](database/README.md) · [表、字段、主外键与唯一约束](database/tables.md) |
| 界面 | [Web 管理端](WEB_UI_DESIGN_SYSTEM.md) · [Android 客户端](ANDROID_UI_DESIGN_SYSTEM.md) · [组织管理实图](images/web-organization.png) |
| 测试 | [系统测试报告](testing/README.md) · [功能检查清单](AI_TEST_CHECKLIST.md) · [资料目录](testing/TEST_MATERIALS.md) |
| 协作 | [OpenSpec 工作流与规格差异](openspec/README.md) · [变更与实现对照](openspec/changes.md) · [分支及提交](../AGENTS.md) |

## 测试证据

- [个人客户专项回归](testing/evidence/personal-regression.csv) · [离线迁移](database/README.md#个人客户迁移与备份) · [新增页](testing/evidence/personal-create.png) · [详情页](testing/evidence/personal-detail.png)

- [开发分支回归明细](testing/evidence/regression.csv)覆盖后端及 Android JVM 用例。[第 13 周原报告](testing/evidence/week13.pdf)附[逐轮数据](testing/evidence/locust.csv)、[吞吐量](testing/evidence/throughput.png)和[响应时间](testing/evidence/latency.png)。

- [非功能指标与覆盖](NON_FUNCTIONAL_REQUIREMENTS.md)对应 2026-12-05 的基线。[性能报告](testing/performance-2026-12-05/report.md)附[原始样本](testing/performance-2026-12-05/results.json)。
- [权限、并发、故障与恢复](testing/nfr-2026-12-05/README.md)附 [HTTP 记录](testing/nfr-2026-12-05/http-results.json)、[日报重试复现](testing/nfr-2026-12-05/journal-retry-finding.json)和[测试套件汇总](testing/nfr-2026-12-05/suite-summary.json)。
- 中期测试工作稿保留[基线](midterm-testing/baseline.md)、[功能清单](midterm-testing/core-inventory.md)、[人员规则](midterm-testing/personnel-rules.md)、[后端人员用例](midterm-testing/cases-backend-personnel.md)、[Web 人员用例](midterm-testing/cases-web-personnel.md)、[重复日期用例](midterm-testing/cases-recurrence.md)与[问题记录](midterm-testing/defects.md)。

## 历史设计与评审

| 范围 | 资料及用途 |
|---|---|
| 2026 年 10 月设计 | [API 0.1](api/Pandora_接口设计_20261009_V0.1.md) · [架构 0.2](architecture/Pandora_技术架构设计_20261009_V0.2.md) · [数据库 0.2](database/Pandora_数据库设计_20261009_V0.2.md) · [V1.3 文档验证](testing/Pandora_V1.3文档验证_20261009.md) |
| 接口联调 | [后端缺口清单](reviews/Pandora_后端接口实现核对与缺口清单_20261013.md) · [PR 28–33 集成评审](pr28-33-integration-review.md) |
| CRM | [dev2 独立演示环境](CRM_V0.1.md) · [早期客户服务工作区](CRM_SERVICE_WORKSPACE.md)。现行分配与订单口径见[客户服务与商城订单](requirements/README.md#56-客户服务及商城订单) |
| Android 设计 | [汇总面板设计背景](PRODUCT.md) · [静态审计](UI_AUDIT_REPORT.md) · [改造路线](UI_REFACTOR_ROADMAP.md) · [阶段验证](UI_REFACTOR_ACCEPTANCE_REPORT.md) |
| 素材与工具 | [UI 审计数据和 CSV](ui-audit-data/) · [静态盘点脚本](tools/android_ui_inventory.py) · [插画裁切脚本](tools/crop_cartoon_assets.py)。脚本会写入产物，复查历史数据时使用对应版本的独立工作树 |

[会议目录](meetings/)尚无纪要。十月整合前的文档可通过 `git ls-tree -r ab32ced docs` 追溯。历史资料见[V1.3 入口](requirements/Pandora_产品需求与设计文档_20261009确认修订版_V1.3.md)、[确认修订说明](requirements/Pandora_产品需求与设计文档_20261009确认修订版_V1.3.md#revision-notes)与[交互设计](requirements/Pandora_产品需求与设计文档_20261009确认修订版_V1.3.md#interaction-acceptance)。
