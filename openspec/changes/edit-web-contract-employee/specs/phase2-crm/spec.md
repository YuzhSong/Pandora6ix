## ADDED Requirements

### Requirement: Change the employee associated with an employment contract

系统 SHALL 允许企业管理员在劳动合同详情中更正该合同对应的签约员工，并限制员工关联在本企业内。

#### Scenario: 修正合同对应的员工
- **WHEN** 管理员在原地编辑时选择其他本企业员工并保存
- **THEN** 合同详情显示新员工，合同按新员工所属部门归类，已有 PDF 保留

#### Scenario: 按更新后的员工关联校验权限
- **WHEN** 关联成功变更且原员工与新员工均为普通员工
- **THEN** 新员工可查看其合同及附件，原员工失去对该合同及附件的访问权限

#### Scenario: 拒绝无效的关联变更
- **WHEN** 提交者缺少管理权限、目标员工不属于本企业，或编辑版本已过期
- **THEN** 拒绝更新并保留当前合同及附件
