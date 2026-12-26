# 高优先级非功能验证

本工具仅接受本机独立后端，没有生产 URL 参数。需要 Java 21 和 Python 3，无第三方 Python 包。

```powershell
# 从 backend 目录执行
.\mvnw.cmd -DskipTests package
python scripts/nfr-verification.py
```

每次创建 `target/nfr/<UUID>`，数据库位于 `source/database.mv.db`，合同位于同目录的 `attachments`。密码、临时交付密钥、身份及会话仅用于测试；外部推送和 AI 配置在子进程中清空。结果 JSON 记录匿名场景、制品哈希和指标，不记录请求体、令牌或密码。

本地故障代理验证请求未转发即断开、响应延迟、任务提交后丢失响应。代理只绑定回环地址，转发到本次测试进程。五路同键创建和同版本编辑使用真实并发 HTTP。它证明接口处理，不证明 Android 按钮状态、相机/相册或实体手机弱网体验。

工具通过仅对本次进程启用的 Actuator shutdown 平稳关闭服务，再冷备数据库与附件，复制到独立恢复目录。确认文件哈希匹配、任务/头像/附件重新读取一致、备份后新增任务不出现在恢复库；另测一次已成功响应写入后的强制进程终止恢复。这不是生产在线备份，也不证明磁盘损坏或任意断电场景。

稳定性阶段持续至少 300 秒，5 个独立会话属于同一用户，目标合计 20 次请求/秒，循环月历、任务、导图、统计和任务详情，记录实际完成请求、错误和延迟。工作集每 5 秒采样，前后用同 JDK `jcmd GC.run` + `GC.heap_info` 比较堆；二者命令在正式采样时间以外。工作集为进程驻留内存，不等于存活 Java 对象。非 Windows 环境工作集记为 null。该阶段使用小规模 API 夹具，万条压力另见 performance-baseline.py。

完整运行约需 7–10 分钟。结束会停止自己的后端和代理。默认保留随机 target 中的测试库便于诊断；不要提交数据库、日志、临时凭据或完整 JUnit XML（包含测试请求与环境）。发布到 docs 时仅复制脱敏结果 JSON 与经过筛选的测试摘要。

已有测试复现（PowerShell，backend 目录；先创建目标目录）：

```powershell
New-Item -ItemType Directory -Force target/nfr-junit-home | Out-Null
# user.home 的绝对路径按本机工作区调整，用于隔离 dev2 的合同测试文件
.\mvnw.cmd '-Dtest=BusinessApiIntegrationTests,CrmIntegrationTests,H2ConnectionLifecycleTests,TaskWorkflowMigrationTests,SharedTaskCompletionMigrationTests' '-DargLine=-Xmx1024m -Duser.home=D:/Code/Pandora6ix/backend/target/nfr-junit-home' test
```

Web 在 `npm ci --ignore-scripts` 准备锁定依赖后运行：

```powershell
node --test tests/apiClient.test.ts tests/auth.test.ts tests/avatar.test.ts tests/editorDraft.test.ts tests/httpAdminRepository.test.ts tests/backendConnection.test.ts tests/feedback.test.ts
```

Android 使用 `ANDROID_HOME=D:\DevTools\Android\Sdk`（按本机调整），只运行会话恢复、缓存隔离、密码更新与首页分页相关逻辑测试。实际命令、内存配置和结果见 docs 的测试摘要。ADB 无连接设备时不能宣称真机完成。

本轮 Android 最终成功命令（android 目录；25 项通过，临时参数）：

```powershell
$env:ANDROID_HOME='D:\DevTools\Android\Sdk'
.\gradlew.bat :app:testDebugUnitTest --tests 'com.pandora6ix.app.data.SessionRestoreTest' --tests 'com.pandora6ix.app.data.AvatarCacheTest' --tests 'com.pandora6ix.app.data.PasswordRenewalTest' --tests 'com.pandora6ix.app.data.HomeTaskBoardTest' --no-daemon --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx1024m -Dfile.encoding=UTF-8' '-Pkotlin.compiler.execution.strategy=daemon' '-Pkotlin.daemon.jvmargs=-Xmx6144m -XX:-UseParallelGC -XX:+UseG1GC'
```

该命令用于本轮测试复现，不是对所有电脑的长期内存设置建议。2GB/4GB 尝试遇到编译堆压力，最终构建及测试用时 5m49s。

本轮发现失败时保留原始结果；单独复测通过不覆盖首次失败。测试用例的“通过”不代表其他未执行路径通过。

日报弱网专项：`python scripts/journal-retry-reproduction.py`。该程序复现当前 Android 请求序列的重复条目问题；进程退出 0 表示**缺陷成功复现**，不表示非功能要求通过。独立证据写入 `target/nfr-journal/<UUID>/results.json`，其中 `requirement_passed=false`。它不使用生产环境，也不操作手机界面。
