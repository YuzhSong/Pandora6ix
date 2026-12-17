# 验证记录（2026-12-17）

- 后端：`mvnw.cmd -Dtest=BusinessApiIntegrationTests,CustomerMembershipTests,CustomerMembershipMigrationTests test`，161 项通过。包含 151 条客户共 16 页、每页不超过 10 条、末页 1 条、零结果 1 页、员工权限内总数与关键词统计、非会员清除编号和到期日。
- Web：`npm run build` 成功；`node --experimental-strip-types --test tests/*.test.ts`，203 项全部通过；lint 完成，无错误，有既有 React 警告。
- OpenAPI 128 个接口生成及校验通过；两个相关 OpenSpec 变更严格校验通过。
- Android：`gradlew.bat :app:assembleDebug :app:compileDebugUnitTestKotlin :app:compileAvatarQaAndroidTestKotlin` 成功。更新 `bundleDebugClassesToRuntimeJar` 后，通过 Gradle 提供的运行类路径直接调用 JUnitCore，CustomerMembershipTest、CustomerAssignmentStateTest、CustomerModelsTest 共 14 项通过；沿用上一轮绕过 Gradle 测试进程启动故障的方式。
- 编译通过的设备测试覆盖连续输入 @客户甲、加载/空结果切换后的文本与焦点保持，以及 1/16 和翻页按钮状态。
- 尝试执行 `connectedAvatarQaAndroidTest` 时，连接手机拒绝独立测试应用安装，返回 `INSTALL_FAILED_ABORTED: User rejected permissions`；设备用例未执行，未绕过安装确认，也未替换正式应用。
- `git diff --check` 通过。

本次未提交、推送或部署。总页数依赖新版后端返回 totalCount/totalPages，客户端先发布到旧后端时不伪造总页数。
