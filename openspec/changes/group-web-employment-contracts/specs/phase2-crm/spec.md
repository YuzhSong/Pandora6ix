## ADDED Requirements

### Requirement: Browse Web employment contracts by department

Web SHALL 提供劳动合同列表与可按公司、部门、团队展开的组织视图。各组织节点按签约员工当前直属组织查询、分页，并应用员工搜索与到期状态筛选。

#### Scenario: 查看组织下的合同
- **WHEN** 管理员展开公司、部门或团队
- **THEN** 显示该组织直属员工的合同，并可展开下级组织查看合同

#### Scenario: 查看无组织合同
- **WHEN** 合同关联员工当前没有有效组织归属
- **THEN** 该合同可在未分配组织组查看
