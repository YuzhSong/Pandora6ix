## Context
IdentityService 将 BCrypt 成本硬编码为 12，集成用例频繁创建和认证账号。
## Goals / Non-Goals
缩短测试计算耗时；保留生产默认强度、鉴权路径和所有现有测试。
## Decisions
构造函数注入 BCrypt 成本，默认 12，测试资源显式使用 4。现有测试数据库独立，测试配置不打入生产成品。保留相同的 BCrypt 算法和未知用户等成本验证。
## Risks / Trade-offs
低成本不验证实际生产计算耗时；补充默认成本和显式测试成本初始化的检查。部署仍保留成品启动验证。

## 发布范围
push 路径限定 backend、web、deploy 与部署工作流文件；Android-only 和规范-only 无云端成品变化，跳过发布。workflow_dispatch 继续支持手动全量验证部署。

## 上传配置
接收器超时由 600 秒延长到 1200 秒，保留超时清理机制。服务器安装脚本已备份并同步；依赖通过 SHA-256 校验后预热缓存。
