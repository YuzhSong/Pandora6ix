# 重复日期方法用例（首批，待人工逐条复核）

> **中期工作稿 · `6b8b482`** · 保留当时的待办、用例及判断。现行测试入口见[系统测试报告](../testing/README.md)。

需求依据：`openspec/changes/recurring-task-schedules/specs/recurring-task-schedules/spec.md` 的 Bounded deterministic recurrence；方法 `com.pandora6ix.backend.domain.task.RecurrenceDates.generate`。输入均为无时区 LocalDate；以下不是整个业务清单。

| 编号 | 类别 | 前置条件 | 输入 | 预期 | 测试位置 |
| --- | --- | --- | --- | --- | --- |
| REC-01 | 正常 | 无 | 2030-01-01 至 2030-01-07，每三天 | 1、4、7 日依次返回，结束日包含 | `RecurrenceDatesTests.dailyIntervalAndInclusiveEnd`，已有 |
| REC-02 | 边界 | 无 | 2028-01-01 至 2028-12-31，每天 | 366 个日期，首尾含边界 | `RecurrenceDatesAcceptanceTests.dailyLeapYearAllowsExactly366Occurrences`，已执行 |
| REC-03 | 异常 | 无 | 同上延长到 2029-01-01 | 抛出 `BusinessException`，状态 422、代码 `VALIDATION_FAILED` | `RecurrenceDatesAcceptanceTests.rejects367Occurrences`，已执行 |
| REC-04 | 正常 | 无 | 从周三 2026-10-28 到周五 11-13，每两周周一和周五 | 10-30、11-09、11-13 | `RecurrenceDatesTests.weeklyAnchorsToMondayAndClipsBothEnds`，已有 |
| REC-05 | 边界 | 无 | 同一天 2026-11-02，周一，选择周一 | 返回该日期一次 | `RecurrenceDatesAcceptanceTests.weeklyIncludesMatchingSingleDay`，已执行 |
| REC-06 | 异常 | 无 | 周一同日仅选周二 | 无符合日期，422 `VALIDATION_FAILED` | `RecurrenceDatesAcceptanceTests.weeklyRejectsRangeWithNoMatchingDay`，已执行 |
| REC-07 | 边界 | 无 | 2028-01-31 至 04-30，每月 | 01-31、03-31，跳过缺失日 | `RecurrenceDatesTests.monthEndDoesNotDrift`，已有 |
| REC-08 | 边界 | 无 | 2030-01-01 到 2031-01-01，间隔 365 天 | 包含开始及 2031-01-01 | `RecurrenceDatesAcceptanceTests.maximumIntervalIsAccepted`，已执行 |
| REC-09 | 异常 | 无 | 间隔 366 | 422 `VALIDATION_FAILED` | `RecurrenceDatesAcceptanceTests.intervalAboveMaximumIsRejected`，已执行 |

AI 交叉检查：REC-02/03 计数按 2028 为闰年核对；REC-06 由实现显式拒绝空日期列表，规范未明确无匹配范围时的错误形式，作为当前契约待人工确认，暂不当成独立业务需求。新增 6 个 JUnit 测试于 2026-11-27 14:57:08 +08:00 执行，通过 6、失败 0、跳过 0（`mvnw.cmd -B -ntp -Dtest=RecurrenceDatesAcceptanceTests test`）。REC-01、04、07 为此前基线执行的已有测试。以上均未人工逐条确认。
