## ADDED Requirements

### Requirement: Directory personnel table order

The Web personnel tables in People and Roles and Organization Management SHALL sort the complete filtered member set by highest configured business role descending, then by display name in Chinese pinyin order ascending, then by personnel ID for equal names. The business order SHALL be FOUNDER, DEPARTMENT_MANAGER, TEAM_LEAD and EMPLOYEE, followed by personnel without a configured business role. Pagination SHALL operate on the sorted result.

#### Scenario: Select a department in either management page

- **WHEN** an administrator selects a department in People and Roles or Organization Management
- **THEN** the visible member table orders higher business roles first and members of the same business level by their display names in Chinese pinyin order

#### Scenario: A member holds multiple roles

- **WHEN** a member holds ADMIN and one or more business roles
- **THEN** the member is ordered by their highest business role and their display name within that level

#### Scenario: Sort before paginating

- **WHEN** a filtered member table spans multiple pages and a higher-ranked member occurs late in the incoming data
- **THEN** the higher-ranked member appears on the first page according to the complete sorted member set, with equal names consistently ordered by personnel ID
