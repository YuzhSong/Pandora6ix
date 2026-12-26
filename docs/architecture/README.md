# 技术架构与运行配置

[启动指南](../../README.md#快速开始) · [接口](../api/README.md) · [数据库](../database/README.md) · [部署脚本](../../deploy/)

Pandora 由两个独立客户端和一个 Spring Boot 应用组成。两端均以服务端会话确定企业与身份。Web 的 Vite 代理只在开发时使用，发布后的静态文件与 API 由 Nginx 同源提供。

```mermaid
flowchart TB
    W["React 19 · 页面与表单"] --> WR["HTTP Repository / API Client"]
    A["Compose · 页面与状态"] --> AR["Kotlin Repository / OkHttp"]
    WR --> G["Vite 或 Nginx"]
    G --> S["Spring MVC · BusinessAuthentication"]
    AR --> S
    S --> C["Controller · DTO 校验"]
    C --> U["用例接口 / Service · 角色、对象、版本、事务"]
    U --> J["BusinessDb · JDBC"]
    J --> D[("H2 文件库")]
    U --> F["合同附件"]
    U --> N["站内通知与设备投递记录"]
    N --> J
    J --> P["PushDeliveryWorker"]
    P -.-> X["JPush"]
    U -.-> I["AI Engine · DeepSeek 或本地兜底"]
```

## 一次请求经过哪些模块

1. Web [App.tsx](../../web/src/App.tsx) 组合页面、会话和导航。[基础资料仓库](../../web/src/data/httpAdminRepository.ts) 与 [API 客户端](../../web/src/api/) 负责鉴权、解析和错误反馈。Android 从 [MainActivity](../../android/app/src/main/java/com/pandora6ix/app/MainActivity.kt) 进入各业务页面，通过 [Repository](../../android/app/src/main/java/com/pandora6ix/app/data/) 和 `ApiClient` 使用 Kotlin 序列化与 OkHttp。
2. [拦截器](../../backend/src/main/java/com/pandora6ix/backend/config/BusinessAuthentication.java) 为业务请求解析 Bearer。登录用 BCrypt 校验密码，只保存会话摘要。重新读取有效账号、企业与角色，拒绝过期或撤销的会话。管理员初始化仍须提供独立授权码。
3. [控制器](../../backend/src/main/java/com/pandora6ix/backend/controller/) 绑定 [请求对象](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java)。部分领域通过 [application](../../backend/src/main/java/com/pandora6ix/backend/application/) 用例接口，其他直接调用 [service](../../backend/src/main/java/com/pandora6ix/backend/service/)。合同控制器和文件处理在 [crm](../../backend/src/main/java/com/pandora6ix/backend/crm/) 包。
4. 服务层按企业 ID 限制读写，再检查对象归属、管理范围或字段授权。关键写操作使用事务、行锁和版本检查。[BusinessResponses](../../backend/src/main/java/com/pandora6ix/backend/api/BusinessResponses.java) 统一包装 JSON，`GlobalExceptionHandler` 映射错误。用 `requestId` 关联客户端错误、服务日志及审计记录。

## 权限边界

| 场景 | 判定依据 |
|---|---|
| Web 管理 | `ADMIN` 是入口条件。组织、人员、系统日志要求管理员，客户分配另需创始人 |
| 日报与通讯录 | [ScopeService](../../backend/src/main/java/com/pandora6ix/backend/service/ScopeService.java) 按组织子树和业务等级计算管理范围。直属上级单独用于审批 |
| 任务派发 | 可选择本企业有效业务成员。公司可见只扩大获批任务的阅读范围，执行权取决于当前执行关系 |
| 客户服务 | 有效联系人、服务说明、授权字段与记录集合由服务端裁剪。超期授权不能继续使用 |
| 合同 | 管理接口按管理员或本人过滤。移动端从本人沿下属链展开，部门和团队边界额外限制可达人员 |

## 附件、文本识别与 OCR 边界

```mermaid
flowchart LR
    F["电子合同"] --> Q{"文件类型"}
    Q -->|PDF| T["Web · PDF.js 读文本层"]
    Q -->|DOC / DOCX| W["后端 · Apache POI 读正文"]
    T --> C["候选字段与月薪解析"]
    W --> C
    C --> H["人工核对与补填"]
    H --> U["人员与合同联合建档"]
    U --> D["合同元数据 + 附件原件"]
```

[PDF 读取](../../web/src/components/crm/contractPdf.ts)使用 `getTextContent`，[Word 处理](../../backend/src/main/java/com/pandora6ix/backend/crm/ContractDocuments.java)通过 `extract-word` 返回正文。[字段提取](../../web/src/components/crm/contractFields.ts)解析姓名、证件、电话、条款与固定月薪。纯图片扫描件没有可提取的文本层时需人工填写，当前链路未集成图像 OCR 服务。预览与入库分开，上传后仍需核对字段。附件由后端验权读取，不能将目录映射为公开静态资源。

## 通知与 AI

站内通知、未读计数、标记已读依赖库中记录。Android 注册安装 ID 和推送注册 ID。后台 [投递任务](../../backend/src/main/java/com/pandora6ix/backend/service/PushDeliveryWorker.java) 从待发送记录中领取任务，复核设备与接收人，按重试时间和租约处理失败。前台读取、服务器受理、系统允许显示、设备送达是不同检查点。无推送凭据仍可使用站内消息。详见 [JPush 配置](../JPush服务器配置指引.md)。

[AI 服务](../../backend/src/main/java/com/pandora6ix/backend/service/ai/) 在后端调用模型，职业地图使用本人近期工作摘要，公司展望受可见范围约束。每日额度在进程内统计，重启后重置。区分生成结果与本地兜底，排查时先核对配置、额度和上游状态。

## 配置速查

默认值见 [application.yml](../../backend/src/main/resources/application.yml) 及相应服务构造参数。敏感值从运行环境提供。`VITE_*` 与移动端构建常量可被用户读取。

| 变量 | 用途 |
|---|---|
| `PANDORA_DB_URL`、`PANDORA_DB_USER`、`PANDORA_DB_PASSWORD` | 默认 H2 文件位于工作目录下 `data/pandora.mv.db`。切换启动目录可能打开新库 |
| `PANDORA_BOOTSTRAP_TOKEN` | 初次初始化用，默认空。完成初始化后撤下 |
| `PANDORA_HANDOFF_KEY` | 32 随机字节的 Base64 编码，供初始凭据加密交付。默认保留 168 小时 |
| `PANDORA_CONTRACT_ATTACHMENT_DIRECTORY` | 默认 `./data/contracts`。单文件 10 MiB，请求 11 MiB |
| `PANDORA_JPUSH_APP_KEY`、`PANDORA_JPUSH_MASTER_SECRET` | 只在服务端注入。Android 通过 Gradle 属性或环境变量 `JPUSH_APP_KEY` 提供同一 AppKey |
| `PANDORA_DEEPSEEK_API_KEY`、`PANDORA_DEEPSEEK_BASE_URL`、`PANDORA_DEEPSEEK_MODEL` | 可选。默认模型 `deepseek-chat` |
| `PANDORA_DEEPSEEK_TIMEOUT_SECONDS`、`PANDORA_AI_DAILY_QUOTA` | 默认单次超时 25 秒、每日每人 30 次 |
| `VITE_API_BASE_URL`、`VITE_BACKEND_BASE_URL` | Web 默认 `/api/v1` 和 `/backend`。本机代理目标由 [vite.config.ts](../../web/vite.config.ts) 读取 |

## 发布与回退

以 [deploy-dev.yml](../../.github/workflows/deploy-dev.yml) 的触发条件为准。`dev` 推送须涉及 `backend/**`、`web/**`、`deploy/**` 或该工作流文件。也可在 `dev` 手动运行。仅文档或 Android 变更不触发该发布。

1. Ubuntu 执行接收器测试、后端打包与 OpenAPI 校验、Web 测试和构建。`check-package.py` 启动精简包检查迁移、健康和匿名访问拦截。
2. [打包器](../../deploy/package-release.py) 生成应用、Web 和依赖清单。受限 SSH 上传缺失依赖与成品，[接收器](../../deploy/receive-release.py) 校验内容和版本顺序后串行激活。
3. `/opt/Pandora/current` 指向具体版本，配置和持久数据独立于发布目录。systemd 运行后端，Nginx 转发 API 及 `/backend/health`。已有站点的附件大小规则要单独核对。
4. 排障时比对工作流 SHA、当前版本与健康检查，再检查业务请求。切回历史程序前确认数据库兼容性，并保留成套备份。主机布局、运维命令及接收器维护见[部署手册](../../deploy/README.md)，其中旧触发说明以工作流为准。
