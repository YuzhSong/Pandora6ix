## ADDED Requirements

### Requirement: Web CRM operation log module filters

Web 系统日志 SHALL 支持客户管理和合同管理模块筛选，并按操作对象显示相应标签。CRM 汇总筛选 SHALL 包含所有 CRM 记录。

#### Scenario: 筛选已有合同或客户日志
- **WHEN** 管理员选择客户管理或合同管理
- **THEN** 系统在整份日志中筛选对应操作，并在列表、详情和导出中显示相同分类
