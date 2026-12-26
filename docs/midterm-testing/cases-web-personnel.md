# Web 人员字段用例（首批，待人工逐条复核）

> **中期工作稿 · `6b8b482`** · 保留当时的待办、用例及判断。现行测试入口见[系统测试报告](../testing/README.md)。

来源：`openspec/changes/fix-web-personnel-validation/specs/organization-directory/spec.md`、`openspec/specs/backend-identity-directory/spec.md`。被测方法位于 `web/src/data/personnelProfile.ts`；本表为方法级，不能证明页面交互或服务端校验。各例无其他前置条件；证件与电话号码均为合成数据，按现有格式契约而非真实性判定。

| 编号 | 方法 | 类别 | 输入 | 预期 | 测试位置 |
| --- | --- | --- | --- | --- | --- |
| WEB-N01 | validatePersonnelName | 正常 | 张三、Alice | 无异常 | `personnelAcceptance.test.ts` |
| WEB-N02 | validatePersonnelName | 边界 | 单个汉字、128 个英文字母 | 无异常 | 同上 |
| WEB-N03 | validatePersonnelName | 异常 | 空、纯空格、前后空格、中英混合、符号、129 个字母 | 抛姓名提示 | 同上 |
| WEB-I01 | validatePersonnelProfile | 正常 | 性别 MALE、15 位数字、6 位数字电话 | 无异常 | 同上 |
| WEB-I02 | validatePersonnelProfile | 边界 | 17 位数字加 X；24 位合法电话 | 无异常 | 同上 |
| WEB-I03 | validatePersonnelProfile | 异常 | 14 位身份证或小写 x | 抛身份证提示 | 同上 |
| WEB-P01 | validatePersonnelProfile | 正常 | 格式化电话 +86 (010) 1234-5678 | 无异常 | 同上 |
| WEB-P02 | validatePersonnelProfile | 边界 | 恰好 6 位数字；24 位数字 | 无异常 | 同上 |
| WEB-P03 | validatePersonnelProfile | 异常 | 仅 5 位数字、25 字符、字母 | 抛电话提示 | 同上 |
| WEB-E01 | validatePersonnelProfile | 边界 | 编辑 partial=true，资料字段全 null | 不抛异常，历史空值可保留 | 同上 |
| WEB-E02 | validatePersonnelProfile | 异常 | 编辑 partial=true，提供空身份证 | 抛身份证提示 | 同上 |

AI 复核：与规范格式、方法实现和 `Contracts.UserCreate/UserPatch` 交叉核对；2026-11-27 14:54（Asia/Taipei）运行 `cd web; node --test tests/personnelAcceptance.test.ts`，7 项通过、0 失败、0 跳过；测试方法中有多个输入子例。人工逐条复核未完成。姓名合法范围如需扩展必须先确认；不把身份证格式校验当作校验位验证。
