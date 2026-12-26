## ADDED Requirements

### Requirement: Assign customer owners from the personnel directory

客户档案 SHALL 支持分配本企业在职启用的员工为负责人，且保留已有归属部门。

#### Scenario: 批量导入时指定负责人
- **WHEN** 管理员为不同客户行选择不同员工后提交导入
- **THEN** 每行保存各自选择的负责人，客户列表显示负责人

#### Scenario: 给整批设置默认负责人
- **WHEN** 管理员设置默认负责人并对个别行指定其他员工或不分配
- **THEN** 未单独设置的行使用默认负责人，其他行使用各自选择

#### Scenario: 为旧档案分配员工
- **WHEN** 管理员在客户详情选择员工并保存
- **THEN** 客户详情、列表和标准 API 返回负责人，操作被记入日志

#### Scenario: 拒绝无效员工或过期版本
- **WHEN** 员工跨企业、已离职、已停用，或更新版本已过期
- **THEN** 系统拒绝写入
