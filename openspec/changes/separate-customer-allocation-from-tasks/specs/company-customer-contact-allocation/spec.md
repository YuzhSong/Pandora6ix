## ADDED Requirements

### Requirement: Company customer workspace
Android SHALL display a 客户 text action immediately left of 通讯录 in the company page for every business employee, matching the directory action's transparent background, typography, icon size and theme color. 客户、通讯录、任务汇总 SHALL remain on a single row with single-line labels, using compact spacing and horizontal scrolling on unusually narrow or enlarged-text viewports rather than wrapping. The My page SHALL omit customer profiles and task creation SHALL omit customer allocation. Founders SHALL view all customer fields and employees SHALL view only active own and direct or indirect subordinate customers with granted fields, retaining membership ordering 金卡、银卡、年卡、演出年卡.

#### Scenario: Employee workspace
- **WHEN** an employee opens 客户
- **THEN** only permitted customers and fields are returned and subordinate scope is shown only when the current hierarchy allows it

#### Scenario: Explicit founder allocation action
- **WHEN** a founder opens the customer list
- **THEN** each customer card exposes a bounded 分配客户 action opening independent allocation directly, while employees have no allocation action and customer list/detail headers omit manual refresh buttons

### Requirement: Founder-only expiring contact allocation
Only founders SHALL create customers and assign one eligible company employee as contact with field grants and a required future expiry. At expiry all employee profile and record routes SHALL deny access and the customer SHALL appear without a contact. Existing unlimited assignments SHALL be revoked during migration as confirmed by the user. Task commands SHALL NOT allocate customers.

#### Scenario: Expiry and reallocation
- **WHEN** an assignment expires
- **THEN** the former contact and its managers cannot retrieve the customer through lists, details, records or historical task links, and founder may independently allocate a new contact

#### Scenario: New customer and employee restrictions
- **WHEN** a founder uses the top-right plus action
- **THEN** an individually entered customer is created without a contact, and equivalent create/allocate requests from non-founders are forbidden

#### Scenario: Task compatibility
- **WHEN** an old client submits customerAssignment with a task
- **THEN** the backend rejects the obsolete command without changing customer assignment or publishing a task

### Requirement: Word employment contracts and themed controls
Android SHALL preview actual Word content and download Word bytes with matching extensions and media type. Existing original attachments SHALL not be overwritten. Customer and contract actions SHALL use current theme controls with visible boundaries and no redundant gray helper captions.

#### Scenario: Word preview
- **WHEN** a permitted user opens a Word contract
- **THEN** its Word content is rendered and its download preserves the Word document format

#### Scenario: Contract person header
- **WHEN** a user opens a person's employment contracts
- **THEN** the header shows that person's name without a gray 劳动合同 subtitle
