## ADDED Requirements

### Requirement: Single-entry personnel detail

The Web personnel directory SHALL provide a compact paginated table with search, organization, role and employment filtering. Each row SHALL offer one obvious path to full details without repeating the management actions inline.

#### Scenario: Open a matching person's details
- **WHEN** an administrator filters the directory and opens a matching person
- **THEN** the detail dialog shows the person's organization path, profile and account information and exposes the same authorized management actions

### Requirement: Readable organization directory

The organization page SHALL show organization names with paths and direct/total counts in a flat selectable directory.

#### Scenario: Navigate to a team
- **WHEN** an administrator selects a team by its path
- **THEN** the existing selected-team detail and allowed management actions remain available
