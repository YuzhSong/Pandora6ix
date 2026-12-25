# system-operation-audit Specification

## Purpose
Define administrator access to the implemented backend-owned operation history without fabricated audit data or reserved-storage placeholders.
## Requirements
### Requirement: Backend-owned audit integration
The Web SHALL provide the system-log destination backed by the implemented operation-log APIs and database audit records. It SHALL show actual supported records, filters, snapshots and errors according to web-operation-history, not describe storage choice or collection as awaiting confirmation. Backend task and journal coverage SHALL describe only existing mutation interfaces; this SHALL NOT introduce a task deletion interface. Unsupported or failed operations SHALL NOT be presented as committed versions. Employee private business endpoints SHALL NOT be requested to construct administrator history.

#### Scenario: Open system logs
- **WHEN** a company administrator opens system logs
- **THEN** the page requests authorized server history and displays loading, real data, empty results or a retryable failure without fabricated events or a storage-pending placeholder

### Requirement: Web CRM operation log module filters

Web 系统日志 SHALL 支持客户管理和合同管理模块筛选，并按操作对象显示相应标签。CRM 汇总筛选 SHALL 包含所有 CRM 记录。

#### Scenario: 筛选已有合同或客户日志
- **WHEN** 管理员选择客户管理或合同管理
- **THEN** 系统在整份日志中筛选对应操作，并在列表、详情和导出中显示相同分类
