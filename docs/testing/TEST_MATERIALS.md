# 测试资料整理说明

2026-12-06：已将项目外的 Pandora 测试资料整理回本项目。后续临时工作区及测试输出应放在项目内部，不再散放于 `D:/Code`。

## 正常使用的资料

| 内容 | 位置 |
|---|---|
| 非功能需求与测试结论 | `docs/NON_FUNCTIONAL_REQUIREMENTS.md` |
| 性能数据和验收汇报提纲 | `docs/testing/performance-2026-12-05/` |
| 高优先级非功能测试证据 | `docs/testing/nfr-2026-12-05/` |
| 性能与故障复现工具 | `backend/scripts/performance-baseline.py`、`nfr-verification.py`、`journal-retry-reproduction.py` |
| 工具操作说明 | `backend/scripts/PERFORMANCE_BASELINE.md`、`NFR_VERIFICATION.md` |
| 测试 OpenSpec | `openspec/changes/measure-calendar-performance/`、`verify-high-priority-nfr/` |
| 历史中期测试记录 | `docs/midterm-testing/` |

测试报告保留原代码基线：性能及非功能测试为 `2654d64`，历史中期测试为 `6b8b482`。搬回资料不等于当前工作分支重新通过这些测试；复现时应使用报告中指定基线。业务代码没有因整理而合并。

## 本地归档

`.local/testing-archive/2026-12-06/` 保存未完成修改及诊断原始资料，由本机 Git exclude 忽略，避免将日志、临时测试库或请求数据提交。

- `midterm-test/tracked-changes.patch`：五个跟踪文件的未提交修改，包含颜色、测试和覆盖率配置，未直接应用到当前业务代码。
- `midterm-test/untracked/`：未提交的新测试及 OpenSpec 等源文件。
- `midterm-test/external-files/`：原先散放在 `D:/Code/midterm-*` 的日志、截图和辅助脚本。
- `performance/`：性能工作区的未提交文件备份、原始运行证据及随机测试库。
- `manifest.json`：来源与归档位置清单。

保留 Git 分支 `codex/midterm-system-test` 和 `codex/performance-baseline` 作为代码基线。恢复历史中期工作时，先使用相应分支和 `base-commit.txt` 核对基线，再审查补丁及未跟踪文件；不要对当前工作区盲目应用补丁。

历史文档或原始日志中的旧绝对路径仅表示运行当时的位置；上述目录是整理后的实际位置。中期测试仍保持未完成状态。
