## ADDED Requirements

### Requirement: First contract is created with personnel
系统 SHALL 仅在创建员工账号的原子事务中首次建立合同及归属。独立合同创建接口 SHALL 拒绝请求。

#### Scenario: Reject independent creation
- **WHEN** 管理员独立提交合同或带附件合同
- **THEN** 返回422且不产生合同或附件

#### Scenario: Personnel onboarding
- **WHEN** 管理员提交新人员与有效合同附件
- **THEN** 账号、合同及附件一起保存，失败时全部回滚

### Requirement: Existing contract ownership is immutable
维护入口 SHALL 只允许修改已关联合同的条款及附件，不能新增、清空或换绑员工。

#### Scenario: Change employee rejected
- **WHEN** 更新请求的员工不同于已保存员工
- **THEN** 拒绝修改，旧条款和附件保持不变

#### Scenario: Maintain existing contract
- **WHEN** 管理员从合同管理或人员卡片编辑条款或替换附件
- **THEN** 保留合同ID和员工ID，按版本更新并记录审计

### Requirement: Maintenance UI excludes creation and linking
Web 合同管理和员工卡片 SHALL 共用维护入口，取消新增合同、待关联及员工选择控件。

#### Scenario: Open contract management
- **WHEN** 管理员打开合同管理或员工合同
- **THEN** 仅提供查询、详情、条款修改及附件维护，归属员工只读
