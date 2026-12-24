# 测试指南与证据

[功能回归清单](../AI_TEST_CHECKLIST.md) · [非功能指标](../NON_FUNCTIONAL_REQUIREMENTS.md) · [性能报告](performance-2026-12-05/report.md) · [非功能证据](nfr-2026-12-05/README.md)

## 本地检查

在各模块目录运行。后端测试使用 [测试配置](../../backend/src/test/resources/application.yml) 的隔离 H2 和较低 BCrypt 成本。Web 集成脚本使用新的回环端口和 `web/.integration/runs/` 下的随机目录。请勿使用生产凭据或上传包含会话、个人资料的日志。

```powershell
# 从仓库根目录开始
cd backend
.\mvnw.cmd verify
python scripts/generate-openapi.py --check

cd ../web
npm ci
npm test
npm run lint
npm run build
$env:PANDORA_INTEGRATION_JAR = '../backend/target/backend-0.0.1-SNAPSHOT.jar'
npm run test:integration

cd ../android
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug

cd ..
python -m unittest discover -s deploy/tests -v
python deploy/check-package.py
openspec validate --all --strict
```

`check-package.py` 依赖已构建的 JAR 与 Web 产物。结果可在 `backend/target/surefire-reports/`、`android/app/build/reports/tests/testDebugUnitTest/` 和 Web 测试终端查看。设备测试使用 `avatarQa` 变体，需独立测试设备或模拟器。

## 开发基线

[ea35e92](https://github.com/YuzhSong/Pandora6ix/commit/ea35e92) · Windows、Java 21.0.6、Node 24.15.0、Python 3.14、Android SDK 35。以下是本地结果，不包含云端发布。

| 层次 | 证据与覆盖 |
|---|---|
| 后端单元、迁移与集成 | 首次 `package` 共 230 项，2 失败、1 跳过。下列两例单独复测均通过。随后完整 `verify` 共 230 项，229 通过、0 失败、1 跳过。`ContractDocumentsTests` 的可选样本未设置 `contract.samples` |
| Web | 215 项测试通过，覆盖目录排序、表单、会话、客户、合同、导入等。lint 保留 React 警告，生产构建成功并提示部分包体较大 |
| Android | 224 项 JVM 单测通过，debug APK 构建成功。未运行仪器测试或安装设备 |
| 跨端功能 | Spring + H2 + Vite 联调脚本通过，覆盖建档、权限隔离、组织转换与删除、重置、CSV、事项版本及会话撤销。在独立内存库按 [API 示例](../api/README.md#初始化与登录) 初始化、登录、读取本人并新建部门，创建测试账号后查到操作日志及详情，随后退出。另用 Chromium 登录隔离企业并查看[组织树](../images/web-organization.png) |
| 接口与部署 | OpenAPI 生成校验通过，存在[日志路由差异](../api/README.md#组织人事与审计)。精简包启动、迁移、健康及受保护接口检查通过。接收器测试 11 项中 8 通过，Linux 链接、旧发布保护和失败回退 3 项在 Windows 跳过 |

下列测试首次分别得到 `0`（预期 1）和 `1`（预期 2）。复测不能确定首次失败原因。调查时保留首次分支、顺序和断言，检查前置数据与完整测试上下文。

```powershell
# backend/
.\mvnw.cmd "-Dtest=BusinessApiIntegrationTests#jobChangeKeepsAccountAndProfileAndValidatesReporting+crmDepartmentGroupsSearchAndPageOnlyTheirCustomers" test
```

## 历史性能与安全证据

2026-12-05 的取样基线为 [2654d64](https://github.com/YuzhSong/Pandora6ix/commit/2654d64)。Windows 11、Java 21、本机 H2 文件库、回环 HTTP，后端堆上限 1 GiB。

| 证据 | 可支持的结论与限制 |
|---|---|
| [性能原始数据](performance-2026-12-05/results.json) | 100、1,000、10,000 条任务，4 个读取接口，同账号并发 1、5、10，36 组共 1,080 次正式采样，0 HTTP 错误。万条月历完整遍历 100 请求耗时 9.38 秒。首页延迟不能代表整月加载或 Android 绘制 |
| [HTTP 安全、并发、故障与恢复](nfr-2026-12-05/http-results.json) | 12 个检查点通过，涉及未授权及跨企业访问、并发写、连接中断、重启和冷备恢复。5 个同用户会话在约 5 分钟内完成 5,991 次混合读取，无失败。未覆盖独立多用户容量、长期稳定性或完整安全审计 |
| [日报重试复现](nfr-2026-12-05/journal-retry-finding.json) | 丢响应后等价重试导致一条变两条，`requirement_passed=false`。需要对当前 Android 请求序列单独回归 |
| [模块历史汇总](nfr-2026-12-05/suite-summary.json) | 当时后端首次 154 项中 1 失败，单例复测通过。Web 最终 58 项通过。环境不足项见原记录 |

复现使用[性能工具](../../backend/scripts/PERFORMANCE_BASELINE.md)和[非功能工具](../../backend/scripts/NFR_VERIFICATION.md)。保留样本、预热、并发模型、版本和错误数。当前版本仍需实机核对个人月历超过一页、消息前后台与账号切换、合同文件预览、CRM 多账号字段隔离以及真实弱网下的提交去重。
