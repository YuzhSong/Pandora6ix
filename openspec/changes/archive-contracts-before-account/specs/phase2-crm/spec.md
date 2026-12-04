## ADDED Requirements

### Requirement: Central contract management and personnel access share records

Web SHALL 提供统一合同管理页面和人员卡片合同入口，共用合同及附件记录。统一页面 SHALL 支持名称或签约人搜索、到期状态及附件状态筛选，包含离职人员的历史合同。

#### Scenario: 集中核对合同
- **WHEN** 管理员按合同名称、签约人、期限状态或附件缺失筛选
- **THEN** 服务端先筛选再分页，列表和组织视图使用相同条件

#### Scenario: 跨入口读取
- **WHEN** 合同由人员建档流程或个人入口保存
- **THEN** 统一页面可查看同一合同和附件，个人入口仍仅查询该人员记录

### Requirement: Share personnel fields with contract onboarding

Web SHALL 在创建账号时仅维护一份姓名和岗位，合同识别结果 SHALL 自动带入人员资料及合同快照。业务角色及组织选择 SHALL 沿用原系统的权限与层级校验。

#### Scenario: 识别并建立人员
- **WHEN** 合同包含乙方姓名、岗位或联系方式
- **THEN** 相应信息填入人员表单，合同保存使用同一姓名和岗位，管理员可以在保存前修正

#### Scenario: 历史签约资料
- **WHEN** 人员资料在入职后变更
- **THEN** 历史合同保留签订时姓名与岗位，人员当前组织仍用于权限范围及分组

### Requirement: Import Word contracts

系统 SHALL 接受 PDF、DOC、DOCX 合同，保留原文件并以实际类型下载。Word 导入 SHALL 按真实文件格式提取正文以自动回填字段，支持扩展名为 DOC 的 OOXML 文件。

#### Scenario: 上传 Word
- **WHEN** 管理员导入有效 DOC 或 DOCX 合同
- **THEN** 自动提取正文并回填，归档后可以下载原文件且保持字节一致

#### Scenario: 文件无效
- **WHEN** 文件损坏、格式不支持或超过 10 MiB
- **THEN** 显示错误并拒绝保存，账号及已有附件不受失败上传影响

### Requirement: Manage signed contracts from personnel cards

Web SHALL 在人员卡片提供合同按钮，并在单人及批量创建账号时要求导入已签合同。每个人员和对应合同 SHALL 原子保存，字段提取结果须可复核。

#### Scenario: 创建人员并导入合同
- **WHEN** 管理员导入合同并确认人员及合同资料
- **THEN** 同时保存账号、合同和附件，任何一项失败均回滚

#### Scenario: 批量逐人核对
- **WHEN** 管理员批量创建人员
- **THEN** 每行需要独立合同及期限，缺失时阻止该批提交，保存失败时停止后续行

#### Scenario: 人员卡片查看
- **WHEN** 管理员点击某人员的合同按钮
- **THEN** 仅展示该人员合同，支持查看附件、关键条款和续签归档

### Requirement: Archive contracts before linking employee accounts

系统 SHALL 允许企业管理员以签约人姓名归档合同，在同企业账号开通后手动关联。

#### Scenario: 无员工账号时归档
- **WHEN** 管理员填写签约人姓名并保存有效合同且未选择账号
- **THEN** 合同可按签约人检索，显示待关联并出现在未分配组织中，普通员工不可访问合同或附件

#### Scenario: 账号开通后明确关联
- **WHEN** 管理员选择本企业账号并保存
- **THEN** 合同归入该账号所在组织，关联员工可访问合同及附件，签约姓名和原附件保留

### Requirement: Extract reviewable contract fields

Web SHALL 支持从有文本层的 PDF 或粘贴正文提取可编辑字段，包括签约人、合同期限、岗位、职责、地点和报酬。

#### Scenario: 提取有值的字段
- **WHEN** 管理员选择有文本层的 PDF 或提交含可识别字段的正文
- **THEN** 自动将识别值回填表单并显示识别数量，管理员可修改后保存且可在详情查看

#### Scenario: 保留人工修正
- **WHEN** 管理员修正字段后再次提取正文
- **THEN** 保留人工修改的内容，更新此前自动识别且尚未修正的内容

#### Scenario: 文本缺失或模板尚未填写
- **WHEN** 文件无法提供文本或正文没有可识别的值
- **THEN** 保持表单可编辑并提示补填
