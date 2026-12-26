# 验证记录（2026-12-17）

- Web：`npm run build` 成功；`node --experimental-strip-types --test tests/*.test.ts`，202 项全部通过。当前 Node 22.17.1 需显式开启类型剥离，否则原 `npm test` 无法加载 `.ts`。
- Web：`npm run lint` 完成，无错误，有已有 React 警告。
- 后端：客户接口新增回归通过；会员校验、授权映射、新旧客户迁移共 6 项针对性测试通过。
- 后端：沙箱内全量测试停在 Mockito 自附加阶段，终止后在沙箱外重跑 `mvnw.cmd test`：225 项，223 通过、1 跳过、1 失败。唯一失败为旧 CustomerTaskMigrationTests 预期两次迁移，新增 V31 后实际三次；修正预期并单独复核通过。全量运行中的 BusinessApiIntegrationTests 155 项通过。
- 早先单独运行业务集时部门日志数量断言出现一次失败，单独复核及后续全量运行均通过，未修改相关业务逻辑或放宽断言。
- Android：`gradlew.bat :app:assembleDebug :app:testDebugUnitTest` 已完成 APK 构建和测试代码编译，但 Gradle 测试进程因 `ClassNotFoundException: GradleWorkerMain` 无法启动。读取 Gradle 的 `testDebugUnitTest.classpath`，直接使用同一 JDK 执行 `org.junit.runner.JUnitCore`，CustomerMembershipTest、CustomerAssignmentStateTest、CustomerModelsTest 共 14 项全部通过。未声称 Gradle 全量单元测试通过，未进行设备交互测试。
- `python backend/scripts/generate-openapi.py --check`：128 个接口契约校验通过。
- `openspec validate simplify-customer-membership --strict` 和 `git diff --check` 通过。

覆盖：电话必填、十位/十二位/字母/全角/国家前缀拒绝、空邮箱允许、非法邮箱拒绝、非会员到期日清除、会员空日期及过去日期身份不变、历史会员信息与授权迁移、员工字段隔离及名称编辑保留联系资料。

本次未提交、推送、部署或执行生产迁移。发布时先部署含 V31 的后端，再发布新版客户端。
