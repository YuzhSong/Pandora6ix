# 高优先级非功能测试证据

主文档：[非功能需求与测试记录](../../NON_FUNCTIONAL_REQUIREMENTS.md)。代码基线：dev `2654d64`。

| 文件 | 用途 | 判读方式 |
|---|---|---|
| [http-results.json](http-results.json) | 12 个独立 HTTP 检查点及五分钟逐请求、资源记录 | 12 个检查通过；5991 次负载请求 0 错误，不能推导所有业务或长期运行通过 |
| [journal-retry-finding.json](journal-retry-finding.json) | 当前 Android 日报等价请求序列的丢响应重试 | requirement_passed=false，一条内容变为两条；复现程序退出 0 是成功复现缺陷 |
| [suite-summary.json](suite-summary.json) | 后端/Web/Android 测试状态及环境不足 | 后端首次 154 项有 1 失败，单次复测通过不抵消首次失败；Web 最终 58 项通过 |

不发布临时测试库、账号、会话、完整请求/响应日志或含环境属性的 JUnit XML。所有真实 HTTP 操作只指向本次随机创建的回环服务。

后端首次命令和单次复测：

```powershell
# backend 目录。先创建 target/nfr-junit-home；绝对路径按本机调整。
.\mvnw.cmd -q '-Dtest=BusinessApiIntegrationTests,CrmIntegrationTests,H2ConnectionLifecycleTests,TaskWorkflowMigrationTests,SharedTaskCompletionMigrationTests' '-DargLine=-Xmx1024m -Duser.home=D:/Code/Pandora6ix/backend/target/nfr-junit-home' test
.\mvnw.cmd -q '-Dtest=BusinessApiIntegrationTests#jobChangeKeepsAccountAndProfileAndValidatesReporting' '-DargLine=-Xmx1024m' test
python scripts/nfr-verification.py
python scripts/journal-retry-reproduction.py
```

完整工具说明：[NFR_VERIFICATION.md](../../../backend/scripts/NFR_VERIFICATION.md)。

本轮没有修改生产实现或部署配置；没有提交、推送或合并。后续修复应在相同场景复测，并保留本次失败基线。
