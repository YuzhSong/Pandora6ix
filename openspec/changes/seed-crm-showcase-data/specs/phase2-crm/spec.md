## ADDED Requirements

### Requirement: Seed showcase data on the shared backend

演示脚本 SHALL 使用现有标准 API 在指定的本机演示企业登记虚构客户与劳动合同，供连接同一后端的客户端按各自权限查询。

#### Scenario: 初始化展示数据
- **WHEN** 演示管理员指定已有员工并运行脚本
- **THEN** 客户覆盖个人、企业及不同会籍场景，合同覆盖已到期、即将到期、有效和未开始状态

#### Scenario: 重复运行
- **WHEN** 再次对同一企业和同一批员工运行脚本
- **THEN** 跳过已有的展示记录
