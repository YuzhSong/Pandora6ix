# 验证记录

日期：2026-12-08。当前变更仅在本地工作区实现，未提交、推送、部署或归档。

## Backend

- `./mvnw.cmd -o -q test`：全量通过，包含普通任务、CRM、dev2 与迁移回归。当时 BusinessApiIntegrationTests 为 153 个用例。
- 最后增加实际数据库写入失败回滚、重复任务引用、人员调岗/升降职及业务员工附带 ADMIN 的边界，并收紧员工组织筛选后，运行：
  `./mvnw.cmd -o -q "-Dtest=BusinessApiIntegrationTests#crmHierarchyAndMembershipOrderingRespectCurrentGrants+customerTaskDispatchIsAtomicIdempotentAndDoesNotGrantOtherRecipients+recurringCustomerTasksAssignOnceAndKeepReferencesOnEveryOccurrence,CustomerTaskMigrationTests" test`：4 个用例全部通过。
- 验证金卡、银卡、年卡、演出年卡跨页顺序；客户真实负责人；同级拒绝；下属间接范围；字段裁剪；管理角色变更和人员调岗即时鉴权；仅创始人分配；客户事务回滚；重试幂等；多接收人不扩权；重复实例保留关联；撤权后任务不返回可访问客户引用；V29 重复迁移不新增标签或覆盖既有颜色。
- Maven 首次因缓存访问及 Maven Central 下载截断未完成。使用同一官方地址分段下载缺失的 poi-ooxml-lite 5.5.1，核对官方 SHA-512 后补入本机缓存，最终离线测试通过；没有调整依赖版本。

## Web

- `npm ci --ignore-scripts --no-audit --no-fund`：本机安装成功；沙箱内第一次 npm 安装异常退出。
- `npm run build`：通过，保留原有大包体积提示。
- 当前 Node 22.17.1 直接 `npm test` 不识别 `.ts`；使用 `node --experimental-strip-types --test --test-reporter=dot tests/*.test.ts` 运行通过。包含代理测试时使用本机网络，沙箱内两项回环代理连接失败；本机重跑全部通过。

## Android

- `./gradlew.bat :app:assembleDebug :app:testDebugUnitTest --console=plain "-Dorg.gradle.jvmargs=-Xmx8192m -Dfile.encoding=UTF-8"`：APK 打包与测试代码编译通过；测试进程因中文用户目录下 GradleWorkerMain 类加载失败而未运行成功。
- `./gradlew.bat :app:testDebugUnitTest --console=plain "-Dorg.gradle.jvmargs=-Xmx2048m -Dfile.encoding=GBK"`：沿用仓库既有临时编码参数，全部单元测试通过。
- 先前 6 GiB 编译在 Kotlin FIR 数据流分析阶段占用接近上限并长时间运行，已中断；本次编译使用临时 8 GiB 参数，未覆盖用户手动修改的 gradle.properties。
- 新增 CustomerModelsTest 覆盖职级筛选能力、裁剪响应解析、客户分配独立载荷、普通日程时间/负责人/标签映射。日周月年视图复用既有日程组件，现有日程单元测试一并运行。
- APK：`android/app/build/outputs/apk/debug/app-debug.apk`。未安装到设备，未进行真机交互、布局与视觉验收。

## 契约及工作区

- `python backend/scripts/generate-openapi.py --check`：127 个操作契约校验通过。
- `openspec validate align-android-crm-task-assignment --strict`：通过。
- `git diff --check`：通过。
- 独立 ADMIN-only 控制台保留现有后台维护读取；业务员工附带 ADMIN 不绕过范围和字段授权，所有客户分配写入仅 FOUNDER。
- 上线顺序：先后端及常规配置的 V29 迁移，再 Web 与 Android。新客户端需要新的能力、范围及任务客户关联契约。
