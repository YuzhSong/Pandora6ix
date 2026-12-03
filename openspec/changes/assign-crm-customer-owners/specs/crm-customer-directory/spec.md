## ADDED Requirements

### Requirement: Assign customer owners from the personnel directory

客户档案 SHALL 支持分配本企业在职启用的员工为负责人，且保留已有归属部门。

#### Scenario: 批量导入时指定负责人
- **WHEN** 管理员选择现有员工并提交导入
- **THEN** 所有有效导入行保存负责人，客户列表显示负责人

#### Scenario: 为旧档案分配员工
- **WHEN** 管理员在客户详情选择员工并保存
- **THEN** 客户详情、列表和标准 API 返回负责人，操作被记入日志

#### Scenario: 拒绝无效员工或过期版本
- **WHEN** 员工跨企业、已离职、已停用，或更新版本已过期
- **THEN** 系统拒绝写入
