## Purpose

Defines the customer profile field contract for the 'other' source detail, extended membership fields, and the商城/order field set, and how these fields are validated and exposed to clients.

## ADDED Requirements

### Requirement: Other source detail
When a customer's source is `OTHER`, the system SHALL accept and store a specific source description supplied by the user, and SHALL expose it in customer detail. For non-`OTHER` sources the description MUST be ignored or cleared.

#### Scenario: Other source with description
- **WHEN** a founder creates a customer with source `OTHER` and a non-blank specific source description
- **THEN** the description is stored and returned in the customer detail

#### Scenario: Non-other source clears description
- **WHEN** a customer with an `OTHER` description is edited to source `MALL`
- **THEN** the specific source description is no longer returned

### Requirement: Extended membership fields
The customer profile SHALL accept and expose these membership detail fields: 会员备注, 会员权益已省金额, 活动参与次数, 未中奖次数, in addition to 会员编号 and 会员到期日.

#### Scenario: Membership fields persisted
- **WHEN** a founder creates a customer with 会员编号, 会员到期日, 会员备注, 会员权益已省金额, 活动参与次数, and 未中奖次数 filled
- **THEN** all six membership values are returned in the customer detail

### Requirement: Order field set
The商城/order information of a customer SHALL use exactly these fields: 订单编号, 收货人, 手机号, 收货地址, 交易单号, 快递公司, 快递单号, 商品信息, 订单金额, 实付金额, 订单状态, 下单时间, 支付状态.

#### Scenario: Order fields accepted
- **WHEN** a customer's商城 record contains all thirteen order fields
- **THEN** all thirteen values are accepted and returned in the customer detail

#### Scenario: Legacy membership keys preserved but not required
- **WHEN** a商城 record contains legacy membership keys such as 会员备注
- **THEN** those keys remain valid and do not cause validation failure

### Requirement: Field grants still apply
The extended membership and order fields SHALL remain subject to the existing per-field grant enforcement for non-full users, using the same grant identifiers as before.

#### Scenario: Unauthorized field hidden
- **WHEN** a non-full user who lacks the grant for 手机号 views a customer's order information
- **THEN** the 手机号 value is omitted from the response
