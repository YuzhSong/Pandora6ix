# Pandora 云端部署

站点：`https://www.rainycode.cn`；业务 API：`https://www.rainycode.cn/api/v1`；健康检查：`https://www.rainycode.cn/backend/health`。Web 与未来 Android 通过同一后端访问云端数据库。

## 自动发布

`.github/workflows/deploy-dev.yml` 监听远端 `dev` 的每次 push（无路径过滤），也支持在 dev 手动运行。GitHub Actions 完成后端测试/打包、OpenAPI 核对、Web 测试/lint/build 和发布器测试后，才上传成品。

CI 另外启动最终精简包，以内存库验证 `/health`、数据库迁移和 `/api/v1/me` 的 401，确认 Spring 实际扫描到了业务控制器和鉴权组件；不是只检查 Maven 编译结果。脚本为 `deploy/check-package.py`。

SSH 专用账号 `pandora-deploy` 仅能执行 root 管理的发布接收器，不具有任意 SSH 命令、PTY、转发或 SFTP 权限。三个 GitHub Actions Secrets 为 PANDORA_DEPLOY_HOST、PANDORA_DEPLOY_KEY、PANDORA_DEPLOY_KNOWN_HOSTS；私钥和 SSH 登录密码不进仓库。官方 setup/checkout actions 固定到已核验的完整提交。

打包工具将 Spring Boot 成品拆为应用类 backend.jar 与内容寻址的 Java 依赖。受限 SSH 先查询服务器缺少的依赖摘要，只传应用、web/、release.json 和缺少的 libraries/ 文件。依赖存于只读缓存，每个发布目录由接收器生成准确的 classpath 链接；不会混用旧版本依赖。release.json 记录提交、runNumber/runAttempt 及逐文件 SHA-256；接收器限制上传大小、解压大小和文件类型，拒绝链接、路径穿越、额外文件、校验不符及过时的发布。完整接收/校验后才获取激活锁，上传有超时，断连不会阻塞后续发布。实际激活串行执行，旧流水线不能覆盖新发布。重跑使用独立 attempt 目录。

发布完成后，`/deployment.json` 返回当前部署的 sha/runNumber/runAttempt/branch，可与 GitHub Actions 对照。域名为 dev 环境，不把 dev 发布自动等同 main 稳定发布。

## 本机 CRM 展示数据

在本机启动标准配置后端并准备好一个独立展示企业及两位员工。用演示管理员执行以下命令，参数替换成演示企业域名和员工登录名。脚本通过交互输入管理员密码；员工密码默认从本机演示账号文件 `%USERPROFILE%\.pandora6ix-dev2\run\demo-access.json` 读取，读不到时交互输入，也可用 `--employee-password` 统一指定。

```powershell
python deploy/seed_crm_showcase.py --base-url http://127.0.0.1:8080 --domain showcase --employees staff1 staff2
```

脚本会加入 12 条虚构客户档案和 5 份劳动合同，并通过 `/crm/customers/{id}/contacts` 把每位客户分配给指定的已有员工（含跟进、活动、商城字段授权与未来有效期）；随后用对应员工的会话为每位客户登记商城订单、活动记录和跟进记录。记录以员工身份提交，符合后端“全权用户/创始人/纯管理员不得作为执行人”的规则。合同也关联这些员工。Web 和 APP 连接同一个标准后端时，可通过现有接口读取权限范围内的数据。示例邮箱与手机号均为虚构保留号段。重复运行会按订单编号/标题/内容跳过已有记录，并补齐尚未授权的客户联系人；加 `--skip-records` 只导入客户与合同、不造记录。

## 云端布局

合同附件现支持 PDF、DOC 和 DOCX，业务层单文件上限为 10 MiB。`pandora.nginx.conf` 为附件归档、Word 正文提取和人员与合同一起创建三个入口配置了 11 MiB 请求上限，容纳 multipart 元数据。已有 HTTPS 站点不会被发布流程覆盖，升级此功能时需由运维同步这条 location 规则到实际站点配置，执行 `nginx -t` 后 reload；仅发布 Java/Web 成品不会更新既有 Nginx 配置。

| 路径/服务 | 用途 |
|---|---|
| `/opt/Pandora/releases/<sha>-<run>-<attempt>` | 不可变 Java/Web 成品 |
| `/opt/Pandora/current` | 当前程序软链接 |
| `/opt/Pandora/libraries/<sha256>.jar` | root 管理的共享依赖缓存，各发布仅链接自己的精确版本 |
| `/opt/Pandora/shared/data/pandora.mv.db` | 云端持久化 H2 文件库，发布不覆盖 |
| `/opt/Pandora/shared/data/contracts/` | 劳动合同 PDF 目录，与数据库一并备份 |
| `/opt/Pandora/config/backend.env` | root-only 数据源/bootstrap 环境；不提交 Git |
| `/opt/Pandora/backups` | 每次发布前停服取得的一致数据库备份，root-only |
| `/usr/local/sbin/pandora-receive-release` | 受限 SSH 发布入口 |
| `pandora-backend.service` | pandora-app 用户、Java 21、回环 18080、堆上限 512 MB |
| `/etc/nginx/sites-available/pandora` | Web、API 反向代理和 HTTPS；Certbot 管理证书配置 |
| `certbot.timer` | HTTPS 自动续期 |

首次迁移的是已停止的本地 H2 文件副本，原文件保留。迁移前核对原库企业/账号/日报/任务均为 0，首次发布后通过受控初始化创建 Pandora 企业及 ADMIN；没有把测试账号或演示任务搬上云。初始化授权码随后关闭，管理员密码仅保存在操作者本机 `%LOCALAPPDATA%\Pandora\cloud-access.md`。现行身份、角色和业务时区规则不变，ADMIN-only 不自动获得业务审批权。

本阶段沿用已验证的单实例 H2，数据库不监听公网。更换 MySQL/PostgreSQL 或扩为多个后端实例，需要另行验证驱动、DDL/事务和迁移；不能让多个独立后端直接共写这个文件。

## 日常运维

```bash
sudo systemctl status pandora-backend nginx --no-pager
sudo journalctl -u pandora-backend -n 80 --no-pager
curl -fsS http://127.0.0.1:18080/health
curl -fsS https://www.rainycode.cn/deployment.json
sudo certbot renew --dry-run
```

每次发布先停止后端，在停止期间备份数据库，然后原子切换程序并重启，等待健康检查；存在短暂重启窗口。若新程序不健康，接收器自动恢复旧程序链接并重启，GitHub Actions 失败。数据库不会自动回退，避免覆盖用户新数据。将来有破坏性迁移时，旧程序可能不再兼容新库；届时需核对备份并显式恢复，不能仅靠代码回滚解决。

手工回滚由有 sudo 的运维账号执行：先确认目标目录来自本应用的 releases、核对该版本数据库兼容性与备份，再停止服务、切换 current 并启动检查。不要直接修改 release.json 冒充另一提交，也不要把任何发布包解压到 shared/data。

服务器原有 Dachuang 的 `/opt/video-monitor`、容器、镜像和证书保持原状态。本次未恢复 FactoryVision/Jenkins、未清理其他项目或更改原有 SSH 登录方式。

## 首次安装或维护发布器

在受控运维会话中上传本目录脚本，确认系统已安装 Java 21、Nginx、Certbot 及 Python3，然后以 root 运行 provision.sh。该脚本只设置 Pandora 用户/目录/systemd/sudoers/站点，不覆盖已有数据库与环境文件；已有 HTTPS 站点配置也保留。专用公钥通过运维会话配置 authorized_keys，私钥加密存入 GitHub Secrets。不要把 `sshkey.md` 或私钥上传到 Git。

## 验证

```bash
python3 -m unittest discover -s deploy/tests -v
python3 deploy/package-release.py --sha "$(git rev-parse HEAD)" --run-number 0 --output /tmp/pandora.tgz
```

Windows 可运行 8 项归档/缓存校验测试，3 项真实软链接/回滚测试只在 Linux 运行。云端和 Actions 均须完整通过 11 项。安装、域名和真实 CI 发布结果见本目录 VALIDATION.md。
# AI 探索馆（DeepSeek）

后端在 root-only 的 `/opt/Pandora/config/backend.env` 读取以下变量，修改后需重启后端（每次 CI 发布会自动重启）：

| 变量 | 说明 |
|---|---|
| `PANDORA_DEEPSEEK_API_KEY` | DeepSeek 密钥；为空时五项 AI 功能返回基础版兜底内容，不对外请求 |
| `PANDORA_DEEPSEEK_BASE_URL` | 默认 `https://api.deepseek.com` |
| `PANDORA_DEEPSEEK_MODEL` | 默认 `deepseek-chat` |
| `PANDORA_DEEPSEEK_TIMEOUT_SECONDS` | 单次请求超时，默认 25；整体预算 40 秒，低于 Nginx `/api/` 的 60 秒 |
| `PANDORA_AI_DAILY_QUOTA` | 每人每个业务日的模型调用上限，默认 30（内存计数，重启清零） |

密钥不得进入 Git、GitHub Secrets、APK 或日志；后端日志只记录功能名、耗时和结果类别。服务器需能出站访问 `api.deepseek.com:443`。紧急关闭：清空密钥并重启后端。

# JPush Android notifications

Create an Android application in the JPush console using the package name `com.pandora6ix.app`. Put its AppKey in the Android build environment as `JPUSH_APP_KEY` or in the local Gradle property `JPUSH_APP_KEY`; the value is public application configuration, but do not commit local property files. Builds without an AppKey remain supported and use in-app notifications only.

Configure the matching JPush AppKey and Master Secret on the backend host as `PANDORA_JPUSH_APP_KEY` and `PANDORA_JPUSH_MASTER_SECRET` in the root-managed backend environment file. Keep the Master Secret out of source control and build artifacts. Restart the backend after changing these values. When either value is missing, notification persistence remains enabled and remote delivery is skipped.

JPush delivery requires a real Android device with network access and notification permission. Emulator delivery is not guaranteed. Android force-stop and vendor battery restrictions may delay or suppress notifications; the persisted in-app notification list remains the source of truth.
