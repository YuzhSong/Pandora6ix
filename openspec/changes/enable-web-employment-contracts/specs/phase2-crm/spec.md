## ADDED Requirements

### Requirement: Web top-level employment contract management

常规 Web 管理端 SHALL 提供独立劳动合同入口，支持登记员工合同、编辑日期与备注、按员工和到期状态查询，并通过认证接口上传或下载不超过 10 MiB 的 PDF。

#### Scenario: 管理员查看和维护劳动合同
- **WHEN** 公司管理员从 Web 顶栏进入劳动合同
- **THEN** 管理员可以查看临期和已到期合同、为本公司员工登记合同并管理 PDF 附件

#### Scenario: 默认配置运行劳动合同
- **WHEN** 常规后端升级到包含劳动合同的版本
- **THEN** 系统创建合同所需的数据表并启用合同 API，且独立开发模式继续使用其原有数据库及附件目录

## MODIFIED Requirements

### Requirement: Isolate phase two execution

独立二期 CRM 工作台 SHALL 继续使用独立 H2、端口及附件目录，Android 演示包 SHALL 指向二期服务。常规配置 SHALL 在常规数据库启用独立劳动合同模块。

#### Scenario: Start phase one with default configuration
- **WHEN** 使用默认配置启动且连接测试库
- **THEN** 常规 API 和劳动合同可用，独立二期 CRM 工作台仍使用其专用配置
