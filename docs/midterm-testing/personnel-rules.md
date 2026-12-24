# 员工资料规则与待确认项（工作稿）

> **中期工作稿 · `6b8b482`** · 保留当时的待办、用例及判断。现行测试入口见[系统测试报告](../testing/README.md)。

本表将规范、代码静态观察与待确认问题分开；静态观察不等于已执行验证。路径相对仓库根目录。人工复核：未完成。

| 字段 | 已记录的需求依据 | 目前实现及入口 | 未确认/待测 |
| --- | --- | --- | --- |
| 姓名 displayName | `openspec/changes/fix-web-personnel-validation/specs/organization-directory/spec.md`：Web 新建和改名只接受全汉字或全英文字母，不接受空白、混合、数字及符号。`backend-identity-directory` 主规范要求创建资料。 | `Contracts.UserCreate/UserPatch` 非空白、最长 128；`web/src/data/personnelProfile.ts` 用 Han 或 ASCII 字母验证，保留输入；`httpAdminRepository.ts` 只验证改动后的姓名；`bulkPersonnel.ts` 预检同规则。后端 DTO 未规定同样字符集。 | 规范与少数民族间隔号、带空格英文姓名的可用性需求存在冲突，需产品确认；后端直接请求是否应强制 Web 字符规则未明确；控制字符、替换字符和编码损坏如何处理待确认。姓名不要求唯一的依据待核对。 |
| 登录名 loginName | `openspec/specs/backend-identity-directory/spec.md` 的管理员修改要求：非空白、无前后空白、至多 128，企业内精确匹配唯一；null/省略保留，冲突回滚。 | 创建 DTO `@NotBlank @Size(max=128)`；PATCH 服务显式检查空白和前后空白，按企业和精确字符串查重；Web 批量预检转小写查重，较后端精确匹配更严格。 | 创建时前后空格是否允许、Web 大小写是否应一致需核对契约；停用和离职是否继续占用应核验。 |
| 身份证 idNumber | 主规范要求新建 15 位数字或 17 位数字加数字/大写 X；历史空值可保留，PATCH null/省略不改变。`openspec/changes/fix-web-personnel-validation` 要求企业内唯一，编辑保持本人原值允许历史重复。 | 后端 DTO 按格式验证，服务按企业和 `UPPER(id_number)` 检查；Web 将输入 trim 并转大写，单人和批量预检重复。 | 目前需求及实现未明确校验位、出生日期和地区码有效性，不能将格式有效等同真实身份证有效；离职/停用占用和跨企业、并发及回滚需实测。 |
| 电话 phoneNumber | 主规范：新建必填，6–24 字符，数字、空格、括号、连字符和可选前置加号，至少 6 位数字；历史 null 保留。`fix-web-personnel-validation` 要求企业内按数字忽略格式唯一。 | 后端 DTO 与 `DirectoryService.validatePhone` 合作校验；数据库保留原格式；Web 批量 trim 后按数字预检；更新保留相同数字时跳过重复检查。 | 同企业、跨企业、停用和离职、并发、格式变体和失败回滚待逐项实测；未确认其必须是中国大陆 11 位手机号。 |
| 性别 gender | 主规范：新建必填 `MALE` 或 `FEMALE`；历史 null 可保留。 | DTO 对创建与更新应用对应注解，Web 允许历史部分资料。 | 其他取值、改为空和失败状态待实测。 |
| 邮箱 email | 当前 `UserCreate/UserPatch`、Web 批量列未发现邮箱字段。 | 人员创建和编辑接口目前未提供邮箱。 | 需确认是否为验收要求中的适用字段；不得自行新增字段。 |

## 通用约束和验证计划

- `DirectoryService.createUser/patchUser` 要求 ADMIN，并先锁企业；服务端按企业查询号码时未过滤状态（代码观察），离职/停用占用行为仍需执行验证。PATCH 旧版本拒绝，事务承诺参见主规范。
- Web 批量预检检查已有与同批重复，但实际请求及并发最终由后端保证；需要检查批量部分成功后的结果和状态，不推定整批原子性。
- `Contracts` 是接口校验，不代表直接调用服务方法会自动运行 Bean Validation；方法级测试应区分服务自身检查与接口约束。
- 确认依据不足的断言列为问题，不以现有实现推定需求；现有 OpenSpec 变更尚未归档，应明确其状态及与主规范关系。
