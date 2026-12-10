## ADDED Requirements

### Requirement: Compact customer search and consistent typography

The Android assignment form SHALL show a light neutral “搜索客户” placeholder and a square search icon action inside the input on the right. It SHALL remove the separate full-width search button and the “客户名称” label. Section titles SHALL use the same typography as “全天任务”. The owner section SHALL have no gray instructional text and service instructions SHALL initially be empty without placeholder text or historical prefill.

#### Scenario: Search and empty service instructions
- **WHEN** a founder opens customer selection and selects a customer with historical service instructions
- **THEN** search uses the compact inline action and the new assignment service instruction remains empty until entered by the founder

#### Scenario: My customer entry matches employment contracts
- **WHEN** the My page displays the customer profile entry
- **THEN** it uses the same settings card and row styling as employment contracts, with no subtitle, while retaining the customer navigation callback

### Requirement: Owner is selected independently and pinned as recipient

The Android form SHALL allow founders to select one owner for an unassigned customer from eligible company employees grouped by expandable departments and teams, using the task recipient organization structure and single selection. An already assigned customer SHALL automatically use its existing owner without allowing a replacement in the task form. The owner SHALL appear once as a fixed task recipient. Other recipients SHALL remain independently editable and SHALL not gain customer profile access automatically.

#### Scenario: Select owner before task recipients
- **WHEN** no task recipients are selected and the founder selects an eligible owner
- **THEN** the owner is automatically included once in the effective task recipient list and cannot be removed using its chip or candidate row

#### Scenario: Change unassigned customer owner and retain collaborators
- **WHEN** the founder changes a pending owner for an unassigned customer or removes the customer assignment
- **THEN** the previously automatic recipient is replaced or released and manually selected collaborators remain

#### Scenario: Reopen task entry without default customer
- **WHEN** a task form is opened with an old draft containing a customer assignment
- **THEN** no customer or automatic customer owner recipient is preselected, while unrelated task draft contents remain

#### Scenario: Select already assigned customer
- **WHEN** a selected customer has an existing owner
- **THEN** that owner is automatically displayed and locked in both the owner area and task recipients; additional task recipients can still be added

#### Scenario: Expand department to select owner
- **WHEN** a selected customer has no owner
- **THEN** departments and teams can be expanded like the task recipient picker and selecting an employee replaces the single pending owner

#### Scenario: Customer selected before owner
- **WHEN** a founder has selected a customer but has not selected an owner
- **THEN** the form remains a delegated task and submission requires selecting the owner, even if only the founder is manually selected as a recipient
