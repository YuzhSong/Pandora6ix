## ADDED Requirements

### Requirement: Web 批量导入入口退场

Web SHALL 撤下客户批量导入和订单批量追加入口，保留历史订单查询和现有逐个新建操作。

#### Scenario: 查看既有订单

- **WHEN** 用户进入订单消费或客户档案的订单页
- **THEN** 用户 SHALL 可以查看历史订单，页面 SHALL 不提供批量追加入口。

### Requirement: 创始人开通会员与按次记录权益

创始人在新增客户时勾选会员 SHALL 开通一年资格，到期后 SHALL 失去有效会员资格。权益 SHALL 逐次记录客户、获赠或中奖月份、奖品及单次价值。

#### Scenario: 记录当月奖品

- **WHEN** 为已开通的客户登记赠礼或中奖
- **THEN** 系统 SHALL 保存此次记录并可在权益记录或时间轴回看。

### Requirement: 创始人独立管理联系人和活动

Android SHALL 以独立模块提供联系人分配和活动创建，入口与写入权限 SHALL 限于创始人。创始人 SHALL 能为活动人工选择客户。

#### Scenario: 中层或员工打开客户入口

- **WHEN** 中层或员工进入客户模块
- **THEN** 系统 SHALL 隐藏两个管理入口并拒绝相应的写入请求。

### Requirement: 合同薪资和员工到期提醒

合同 SHALL 支持结构化薪资并保留原报酬条款。系统 SHALL 在到期前 60 天和 30 天各向合同员工发送短信。

#### Scenario: 每个提醒节点只发送一次

- **WHEN** 同一合同到期日的同一提醒节点被重复扫描
- **THEN** 系统 SHALL 避免重复投递给员工。
