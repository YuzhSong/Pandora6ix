# customer-membership-details Specification

## Purpose
规定客户会员身份、到期日与联系方式的录入和兼容规则。会员标识独立于到期日期，历史授权迁移保持原有可见范围，客户端与服务端按相同规则校验电话和邮箱。

## Requirements
### Requirement: Binary customer membership
The system SHALL represent customer membership with a boolean isMember independent of membership expiry. Customer creation, editing, profiles, lists and allocation SHALL expose no membership tier or manual membership status choices. Membership inputs SHALL be grouped under 会员详情 with 是否为会员, membership number and a date picker.

#### Scenario: Non-member customer
- **WHEN** a customer is saved as a non-member
- **THEN** the client hides and clears membership number and expiry and the server persists neither value even if one was supplied

#### Scenario: Member expiry
- **WHEN** a member selects or clears a valid expiry date
- **THEN** the selected date or empty value is saved without changing the membership boolean

#### Scenario: Historical customer authorization
- **WHEN** historical membership data and tier/status grants are migrated
- **THEN** membership data implies membership and old membership grants become isMember grants without granting additional contact fields

### Requirement: Contact validation
Clients and server SHALL require a phone and accept a blank optional email. A trimmed phone MUST contain exactly eleven ASCII digits. A nonblank trimmed email MUST have one @, nonempty local and domain components, a dot in the domain and no whitespace. Invalid input SHALL show a clear error and prevent persistence.

#### Scenario: Invalid phone
- **WHEN** a phone is blank or contains ten or twelve digits, letters, separators or a country prefix
- **THEN** saving is rejected with an eleven-digit phone hint

#### Scenario: Invalid email
- **WHEN** an email omits @ or has empty components or whitespace
- **THEN** saving is rejected with an email format hint

#### Scenario: Valid and empty contact information
- **WHEN** the phone contains eleven digits and email is blank or a conventional email
- **THEN** contact validation passes
