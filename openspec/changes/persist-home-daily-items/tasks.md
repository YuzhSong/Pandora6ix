## 1. 服务端持久化

- [x] 1.1 新增个人待办表及账号、日期索引。
- [x] 1.2 实现带字段校验和账号隔离的分页读取、创建、更新、删除 API。
- [x] 1.3 增加服务端持久化、重启读取、跨账号拒绝和迁移幂等测试。

## 2. Android 同步

- [x] 2.1 增加个人待办 API 仓库与旧本机记录的一次性安全迁移。
- [x] 2.2 首页改为云端加载和写入，失败提示且不误报保存成功；日志读取同步后的数据。
- [x] 2.3 增加迁移与账号切换的关键回归检查。

## 3. 验证

- [x] 3.1 运行后端、Android 相关检查及 OpenSpec 严格验证，记录结果。

## 验证记录

- 后端定向测试 `BusinessApiIntegrationTests#personalDailyItemsPersistAndStayPrivateAcrossAccounts` 与 `CrmMigrationTests` 通过；`mvn -DskipTests package` 通过。
- 后端全套测试首次为 201 项中 1 项失败：旧 CRM 迁移测试把最新版本误作为 V17 基线。已修正基线目标并重跑；随后 `mvn -q test` 全套通过。
- Android `compileDebugKotlin` 通过；`testDebugUnitTest` 执行 196 项。既有 `DesignTokensTest.statusMappingFollowsDesignSystem` 发现 `ACTIVE/IN_PROGRESS` 色调实现与设计规范不符；该修复作为同分支的独立提交处理，修正后全套测试通过。
- `python backend/scripts/generate-openapi.py --check`、`openspec validate persist-home-daily-items --strict` 与 `git diff --check` 通过。
