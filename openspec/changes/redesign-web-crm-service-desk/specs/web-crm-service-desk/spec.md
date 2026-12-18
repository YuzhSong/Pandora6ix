## ADDED Requirements

### Requirement: 创始人内部活动邀约

Web SHALL 允许创始人创建活动，填写日期和地点并手动选择本企业客户。系统 SHALL 保存活动及邀请关系。

#### Scenario: 保存两位受邀客户

- **WHEN** 创始人保存活动和两位已选客户
- **THEN** 活动列表 SHALL 读取该活动和两位受邀客户。

### Requirement: 会员逐次权益登记

Web SHALL 登记客户获得赠礼或中奖的月份、礼品名称和单次金额。系统 SHALL 保持权益登记与内部活动邀约独立。

#### Scenario: 记录一份寄送礼品

- **WHEN** 创始人为客户登记一次当月赠礼
- **THEN** 权益页面 SHALL 展示该客户、本次礼品、月份和金额。

### Requirement: 联系结果及批量录入

联系安排 SHALL 以单个结果表展示，并保持历史查阅。Web SHALL 提供客户批量录入及指定客户订单批量追加。

#### Scenario: 筛选已完成安排

- **WHEN** 用户筛选已完成联系
- **THEN** 页面 SHALL 仅展示匹配记录及一个结果表。
