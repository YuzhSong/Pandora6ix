# Pandora6ix · 潘多拉

Pandora 是企业内部的任务协作、工作日志与客户服务系统。CRM 只为个人建档，企业是组织与数据隔离的边界。员工在 Android 上安排每日事项、接收任务和提交日报。管理者可以查看团队工作、处理审批、分配客户联系人。Web 管理端供管理员维护组织、人员、劳动合同和客户业务，查询操作记录。

[快速开始](#快速开始) · [产品需求与设计](docs/requirements/README.md) · [系统测试报告](docs/testing/README.md) · [API 参考](docs/api/README.md) · [文档索引](docs/README.md) · [贡献指南](docs/openspec/README.md)

![Web 组织管理页，左侧为组织树，右侧为选中节点的下级组织与直属成员](docs/images/web-organization.png)

*Web 管理端使用本地独立数据库和虚构组织。*

## 系统组成

```mermaid
flowchart LR
    W["Web 管理端"] -->|同源代理| B["Spring MVC · /api/v1"]
    A["Android"] -->|HTTPS + Bearer| B
    B -->|JDBC| D[("H2 · Flyway")]
    B --> F["合同附件目录"]
    B -.可选.-> P["JPush / DeepSeek"]
```

| 目录 | 技术与职责 |
|---|---|
| [android/](android/) | Kotlin、Jetpack Compose、Material 3、OkHttp。首页、公司日历与成员、任务审批、客户跟进、日志、AI 探索馆和个人设置 |
| [web/](web/) | React 19、TypeScript、Vite 8。组织和人员目录、账号交付、公司事项、客户与订单、合同识别与维护、系统日志 |
| [backend/](backend/) | Java 21、Spring Boot 4、JDBC、H2、Flyway。认证授权、业务事务、文件、消息及可选 AI 服务 |
| [deploy/](deploy/) · [.github/](.github/) | 发行包、发布接收器、网关与 GitHub Actions |
| [docs/](docs/README.md) · [openspec/](openspec/) | 使用和维护指南、正式需求、测试证据、主规范与变更 |

## 快速开始

在仓库根目录为各模块分别打开 PowerShell 终端。各模块可以独立构建。安装所需模块的工具，后端使用 JDK 21 和自带 Maven Wrapper，Web 使用 Node.js 24 与 npm，Android 使用 JDK 21、Android SDK 35 和自带 Gradle Wrapper。将 `JAVA_HOME` 指向 JDK 根目录。首次构建需要下载依赖。

### 1. 启动本地 API

**首次使用空库**，请先按[初始化示例](docs/api/README.md#初始化与登录)设置本机授权码、启动服务并创建企业和首位管理员。仓库不提供默认登录密码。已有本地数据库时可直接运行以下命令。

```powershell
cd backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.address=127.0.0.1"
```

另开终端执行 `Invoke-RestMethod http://127.0.0.1:8080/health`，预期 `status` 为 `UP`。默认库位于 `backend/data/pandora.mv.db`，合同在 `backend/data/contracts/`。应用启动时自动迁移。

### 2. 运行 Web

```powershell
cd web
npm ci
npm run dev
```

访问 Vite 输出的地址，通常为 `http://localhost:5173`。用 `登录名@企业域` 和密码登录，账号须有 `ADMIN`。默认将 `/api/v1` 代理至 `http://127.0.0.1:8080`。如需更改，在 `web/.env.local` 设置 `BACKEND_PROXY_TARGET`（仅 origin）并重启 Vite。直连 Spring 时 `BACKEND_HEALTH_PATH=/health`，经项目网关时用 `/backend/health`。登录前确认代理指向预期环境，写入会在目标库生效。

### 3. 构建 Android

用 Android Studio 打开 `android/`，通过 SDK Manager 安装平台 35。命令行可用 `ANDROID_HOME` 指定 SDK。选择 `app` 的 debug 变体，在 Android 7.0（API 24）及以上设备运行。

```powershell
cd android
.\gradlew.bat :app:assembleDebug
```

APK 位于 `app/build/outputs/apk/debug/`。标准 debug 的 [API_BASE_URL](android/app/build.gradle.kts) 指向团队 HTTPS 服务，安装后不会自动接入本机 Spring。仅用授权测试账号联调。`dev2` 是另一套隔离 CRM 环境，接口、端口和迁移均有差异。

### 构建与测试

| 工作目录 | 命令 |
|---|---|
| `backend/` | `.\mvnw.cmd verify`，另用 `python scripts/generate-openapi.py --check` 核对契约 |
| `web/` | 安装依赖后分别运行 `npm test`、`npm run lint`、`npm run build`，产物在 `dist/` |
| `android/` | `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug` |
| 仓库根目录 | `python -m unittest discover -s deploy/tests -v`，`openspec validate --all --strict` |

详见[系统测试报告](docs/testing/README.md)中的环境、数据隔离和已知限制。

## 部署与协作

已有 CRM 库升级前先阅读[个人客户迁移与备份](docs/database/README.md#个人客户迁移与备份)。存量非个人档案须在停写后列明影响并经确认处理。升级前还需检查同一租户内的手机号和非空邮箱冲突。客户可以同名。

[dev 发布工作流](.github/workflows/deploy-dev.yml)只在 `dev` 上手动触发或推送涉及后端、Web、部署目录或工作流自身时运行。它验证并发布后端与 Web。Android 需单独构建和分发。服务端变量、迁移和回退见[架构与部署](docs/architecture/README.md)和[数据存储](docs/database/README.md)。

从最新 `origin/dev` 创建个人分支。非简单变更先建立 [OpenSpec](docs/openspec/README.md)，再按任务开发、验证并向 `dev` 提交 PR。由非作者审阅，合并并验证后归档。稳定版本经 PR 集成到 `main`，`LoFi` 保留给 Android 低保真工作。提交格式、敏感信息与模块边界见 [AGENTS.md](AGENTS.md)。
