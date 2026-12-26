## ADDED Requirements
### Requirement: Single customer detail navigation
Android customer details SHALL expose only the existing top section navigation and SHALL NOT render a secondary timeline filter button or type choices below customer fields. The profile timeline SHALL request all authorized record types with existing pagination and original-record actions.
#### Scenario: Customer profile navigation
- **WHEN** a user opens customer details
- **THEN** the top authorized section tabs remain and no secondary filter appears below customer fields
#### Scenario: Authorized timeline records
- **WHEN** the profile timeline loads or advances a page
- **THEN** it requests an empty type filter and retains server permission filtering and the original-record action
