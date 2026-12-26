# 中期测试：基线工作记录（进行中）

> **中期工作稿 · `6b8b482`** · 保留当时的待办、用例及判断。现行测试入口见[系统测试报告](../testing/README.md)。

> 2026-12-06 整理注记：历史独立工作区已归档，未完成修改及原始日志移至项目内 `.local/testing-archive/2026-12-06/midterm-test/`。下文旧路径为历史记录。此项测试仍未完成，未恢复执行。详见 [整理说明](../testing/TEST_MATERIALS.md)。

- 测试工作区：`D:\Code\Pandora6ix-midterm-test`，分支 `codex/midterm-system-test`。
- 基线提交：`6b8b4821f40fc0d830a9f028cb4ef7585067d04e`；2026-11-27 查询远端 `Android-syz` 为同一 SHA。远端 `dev` 为 `b0f11967de3e0a9076d37ad14d3ae3027f8d7382`；本记录不能代表其他分支。
- 原工作区存在未跟踪文件，未修改。基线基于所选提交，不包含未跟踪内容。
- 参考：中期验收要求 PDF 第 1 页要求核心方法各至少三例（正常、边界、异常），等价类与边界值分析、JUnit 和人工逐条复核；Week09 课件共 28 页，介绍方法级单元测试、JUnit 和覆盖率分析。该 PDF 未给出覆盖率百分比阈值。
- 本次为 AI 生成测试方案，人工逐条复核尚未执行，不得标为完成。
- 后端测试配置 `backend/src/test/resources/application.yml` 指向内存 H2；禁止将任何验证指向共享生产数据库。

## 基线命令和观察（2026-11-27，Asia/Taipei）

| 模块 | 命令 | 当前结果 |
| --- | --- | --- |
| Web | `npm ci` | 成功；npm 报告 1 个高危漏洞，待分析 |
| Web | `npm test` | 161 通过，0 失败，0 跳过 |
| Web | `npm run lint` | 成功，有现存警告 |
| Web | `npm run build` | 成功，有大包警告 |
| 后端 | `mvnw.cmd -B -ntp verify` | 183 测试通过、0 失败、0 跳过；BUILD SUCCESS，14:55:48 +08:00 |
| Android | `gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` | 首次未配置 SDK；配置 SDK 后 assembleDebug 完成，193 测试中 1 项失败，lint/总进程仍在运行；修订后待复测 |

完整原始运行日志暂存 `D:\Code\midterm-*-baseline.log`、`D:\Code\midterm-web-*.log`，后续需整理可交付记录。运行中不代表成功。

## 已发现的规则来源与待确认项

- `openspec/changes/fix-web-personnel-validation/specs/backend-identity-directory/spec.md`：同企业身份证和电话唯一，电话比较数字；并发应只允许一次创建；历史重复身份证保持原值时允许编辑。核实其实现、历史数据和测试覆盖仍在进行。
- 同变更 `organization-directory/spec.md`：Web 新建和改名接受纯汉字或纯英文字母；拒绝混合文字、空白、数字及符号。少数民族间隔号、带空格姓名与此约束冲突，是否应支持需人工决定；不能直接当成已确认缺陷而改变规则。
- `backend/README.md`：登录名同企业内唯一，1–128 字符且前后不含空白；更新本人值、跨企业和失败回滚等情况仍需对照契约及测试验证。
- 字段完整规则、停用账号占用、身份证校验位、邮箱字段及各入口一致性尚未完成确认。

Web 全量覆盖运行 `node --experimental-test-coverage --test tests/*.test.ts`：168 通过、0 失败、0 跳过。Node 报告对已加载文件统计行 97.63%、分支 88.60%、函数 92.43%；不包括未加载的页面，不代表完整 Web 工程覆盖率。`personnelProfile.ts` 分别为 100%、94.12%、100%。原始输出 `D:\Code\midterm-web-coverage.log`。
