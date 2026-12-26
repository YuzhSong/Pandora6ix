## ADDED Requirements

### Requirement: Shared customer work tags
The enterprise tag catalog SHALL include 「与客户开会」 with default color #8B9DCC and 「拜访客户」 with default color #69AFA3 for new and existing enterprises through idempotent provisioning. Existing same-name tags SHALL retain their IDs, customized colors and enabled state. Clients SHALL consume the shared catalog and apply ordinary primary/secondary selection, calendar coloring and AND filtering rules.

#### Scenario: Existing enterprise upgrade
- **WHEN** the customer tag provisioning runs more than once for an enterprise
- **THEN** each missing tag is added once and existing same-name tags are neither duplicated nor re-enabled.

#### Scenario: Customer meeting primary tag
- **WHEN** an employee chooses 「与客户开会」 first while creating a task
- **THEN** it becomes the primary tag and determines ordinary task calendar colors and tag filtering behavior.
