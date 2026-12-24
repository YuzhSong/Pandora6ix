## ADDED Requirements

### Requirement: Customer directory and details use the application theme and grouped panels

Android SHALL render the active account theme, with one card per customer with alphabet headings outside cards. Customer identity and authorized fields SHALL share one card; a full-width chooser SHALL switch between the complete timeline, authorized follow-up history and authorized order records. Below the supported reading width at larger font scales, the grid SHALL become a single column.

#### Scenario: Directory letter headings are outside customer cards

- **WHEN** a user opens the customer directory
- **THEN** customers each have a single independent card below an external name-initial heading
- **AND** customer search and the existing role-based filters remain available

#### Scenario: Customer records use separate mobile views

- **WHEN** a user opens an accessible customer
- **THEN** the identity and authorized profile fields share one card above the record selector
- **AND** the timeline uses a date-ordered vertical rail with links to permitted source records, including authorized activity events, orders, follow-ups and entitlement uses
- **AND** the follow-up history uses only follow-up events with independent pagination; creating follow-ups is available only with the existing employee grant
- **AND** the order option appears only when order data are exposed in the existing profile response
- **AND** the order view uses one horizontally scrollable table with a fixed detail action, revealing only fields in the authorized source

#### Scenario: Record pagination does not dominate the content

- **WHEN** the current record page can neither advance nor go back
- **THEN** no pager is displayed
- **AND** a paginated record section uses a compact previous/page/next footer when applicable

### Requirement: Multiple employee grants are labeled follow-up permissions

The existing customer authorization action SHALL be called 跟进权限 and SHALL NOT create a one-off contact plan. Only an eligible role SHALL get the edit action; existing multiple-employee grant behavior SHALL be preserved without implying an exclusive owner.

#### Scenario: Founder grants visibility to multiple employees

- **WHEN** an eligible founder selects several employees in 跟进权限
- **THEN** the existing form supports different visible fields, service instructions and expiry per employee
- **AND** saving changes customer access grants only, not follow-up assignment records

#### Scenario: An employee cannot edit customer permissions

- **WHEN** a user lacks customer assignment capability
- **THEN** the customer directory does not offer 跟进权限

### Requirement: Follow-up editing uses the application editor layout

The mobile follow-up editor SHALL use the existing journal editor surface and theme, centered within the safe screen bounds, with compact date and time controls on one row labeled 记录时间, follow-up methods in a single horizontally scrollable pill row, a larger multiline content field, scrollable form content, and a fixed action footer.

#### Scenario: An authorized employee opens the follow-up editor

- **WHEN** an employee with the existing follow-up creation grant opens the follow-up history and selects the add action
- **THEN** the editor provides editable date and time, method, required content, optional feedback and outcome
- **AND** selecting Other reveals the required custom method field
- **AND** saving preserves the existing follow-up API and validation
- **AND** the keyboard and navigation insets do not obscure the action footer.
