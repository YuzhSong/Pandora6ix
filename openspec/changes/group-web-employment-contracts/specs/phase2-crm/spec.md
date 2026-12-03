## ADDED Requirements

### Requirement: Browse Web employment contracts by department

Web SHALL 提供劳动合同列表与可展开的部门视图。部门视图 SHALL 按员工当前组织归属分组，并在每个部门内分页和应用员工搜索与到期状态筛选。

#### Scenario: 查看部门下的合同
- **WHEN** 管理员展开一个部门
- **THEN** 显示该部门直属员工及其团队员工的劳动合同

#### Scenario: 查看无部门合同
- **WHEN** 合同关联员工当前没有部门归属
- **THEN** 该合同可在未分配部门组查看
