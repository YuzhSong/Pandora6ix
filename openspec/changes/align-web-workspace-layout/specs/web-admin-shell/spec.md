## ADDED Requirements

### Requirement: Stable workspace header across admin routes

The Web admin header SHALL use shared positioning and gutters on CRM and non-CRM pages, regardless of each route's content width or scroll layout.

#### Scenario: Switch from personnel to customers
- **WHEN** an administrator switches between personnel, customers, and contracts
- **THEN** the brand and the visible navigation slots keep their screen positions, except for scrolling needed to expose an offscreen selection at a narrow viewport

### Requirement: Aligned contract attachment actions

The Web contract detail dialog SHALL use separate sections for metadata and attachments and align both attachment action groups to a common right edge.

#### Scenario: Open an archived Word contract
- **WHEN** an administrator opens a contract that has an archived Word attachment
- **THEN** the file name appears apart from the preview and download controls and the replace controls align with the same right edge

#### Scenario: Open a contract on a narrow viewport
- **WHEN** the dialog cannot fit both sections side by side
- **THEN** the sections stack and all attachment actions remain reachable
