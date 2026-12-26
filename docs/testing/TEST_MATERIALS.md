# 测试资料目录

[测试入口](README.md) 汇总运行环境、复现命令、覆盖范围与失败记录。

| 基线 | 资料 |
|---|---|
| 2026-10-09 | [V1.3 文档验证](Pandora_V1.3文档验证_20261009.md)，仅检查文档 |
| `6b8b482` | [中期测试工作稿](../midterm-testing/baseline.md)，用例与缺陷保留原状态 |
| `2654d64` | [性能采样](performance-2026-12-05/report.md)及[非功能结果](nfr-2026-12-05/README.md) |
| 2026-12-17 | [第 13 周非功能报告](evidence/week13.pdf)及[逐轮采样](evidence/locust.csv) |
| `ea35e92` | [开发分支回归](README.md)及[后端与 Android 用例明细](evidence/regression.csv) |
| 2026-12-25 | [最终测试报告](README.md)、[200 人本地压测汇总](evidence/locust-200/summary.json)、[逐接口结果](evidence/locust-200/endpoint-summary.csv)及[原始采样](evidence/locust-200/plateau-requests.json.zip) |
| 现行用例 | [人工检查清单](../AI_TEST_CHECKLIST.md)、[后端测试](../../backend/src/test/)、[Web 测试](../../web/tests/)、[Android 单测](../../android/app/src/test/)、[设备测试](../../android/app/src/androidTest/) |

历史记录中的盘符、补丁、临时库和个人备份只描述原始环境。需要复现实验时使用报告给出的 Git 基线和隔离数据。旧资料搬迁说明保留在 `git show ea35e92:docs/testing/TEST_MATERIALS.md`。
