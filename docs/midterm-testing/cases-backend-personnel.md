# 后端员工接口用例（首批增补，待人工逐条复核）

> **中期工作稿 · `6b8b482`** · 保留当时的待办、用例及判断。现行测试入口见[系统测试报告](../testing/README.md)。

需求依据：`openspec/specs/backend-identity-directory/spec.md` 中 Personnel profile and account maintenance；`openspec/changes/fix-web-personnel-validation/specs/backend-identity-directory/spec.md` 中企业内唯一。测试通过 MockMvc 请求，数据为各测试独立合成企业，代码位置 `BusinessApiIntegrationTests`。以下是增补，不代表全部方法、API 和业务已覆盖。

| 编号 | 方法/接口 | 类别 | 前置条件 | 输入 | 预期 | 测试方法 |
| --- | --- | --- | --- | --- | --- | --- |
| PER-01 | `DirectoryService.patchUser` / PATCH `/admin/users/{id}` | 正常 | 员工已有证件与电话 | 保留本人原值，同时改姓名 | 200、值与姓名持久化、版本增加 | `personnelSameValuesAndDisabledOccupancy` |
| PER-02 | `DirectoryService.createUser` / POST `/admin/users` | 边界/异常 | 员工已停用，号码仍在其记录中；唯一性检查不限定在职状态 | 新员工使用停用者证件，另一次使用格式不同但数字相同的电话 | 分别 409 `ID_NUMBER_TAKEN`、`PHONE_NUMBER_TAKEN`，失败账号均不存在 | 同上 |
| PER-03 | `DirectoryService.createUser` / POST `/admin/users` | 正常 | 两个独立企业各有组织和管理员 | 第二企业使用第一企业员工的证件及电话 | 201；两企业各一份记录，互不冲突 | `personnelNumbersAreScopedToEnterprise` |
| PER-04 | `DirectoryService.patchUser` / PATCH `/admin/users/{id}` | 异常 | 两个员工存在；记录目标原始版本、姓名、号码与角色 | 同时改姓名、角色和证件为他人证件 | 409 `ID_NUMBER_TAKEN`；目标姓名、版本、证件、电话和角色均不变 | `duplicatePersonnelUpdateRollsBackAllChanges` |

AI 交叉检查：已对照企业锁、按企业号码查询和事务方法，以及现有并发测试；停用是否占用在规范措辞中未明确豁免，代码未按状态过滤，需人工确认此解释。未执行或未人工逐条确认。
