## Purpose

规定 Android 新增客户表单中“会员到期日”的输入方式、合法格式与日期选择交互，确保写入的值符合后端 `yyyy-MM-dd` 日期解析要求。

## ADDED Requirements

### Requirement: 会员到期日通过日期选择器录入
新增客户表单的“会员到期日” SHALL 以“选择会员到期日”按钮呈现，MUST NOT 使用自由文本输入框。点击按钮 SHALL 弹出与分配联系人“选择有效期”相同的日期滚轮选择器（年/月/日三列，按真实天数收敛）。

#### Scenario: 打开日期选择器
- **WHEN** 用户在新增客户表单点击“选择会员到期日”按钮
- **THEN** 弹出日期滚轮选择器，初始日期为已选日期或当天

#### Scenario: 确认选择日期
- **WHEN** 用户在日期滚轮中选择年月日并确认
- **THEN** 按钮显示所选日期，表单以 `yyyy-MM-dd` 格式记录该值

#### Scenario: 取消选择日期
- **WHEN** 用户关闭日期选择器而未确认
- **THEN** 原有已选日期保持不变，按钮文案不变

### Requirement: 会员到期日值格式合法且随表单提交
表单记录的会员到期日 SHALL 为合法的 `yyyy-MM-dd` 日期字符串，后端 SHALL 能按 `LocalDate.parse` 解析。保存客户时该值 SHALL 随 `details` 一并提交；未选择时 SHALL NOT 写入该字段。

#### Scenario: 保存含到期日的客户
- **WHEN** 用户选择会员到期日后保存客户
- **THEN** 提交的请求 `details` 中 `membershipExpiresOn` 为所选 `yyyy-MM-dd` 日期

#### Scenario: 未选择到期日
- **WHEN** 用户未选择会员到期日即保存客户
- **THEN** 提交的 `details` 不包含 `membershipExpiresOn` 字段
