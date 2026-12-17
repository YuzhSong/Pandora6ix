## ADDED Requirements
### Requirement: Stable customer search
The customer directory SHALL retain its search input and keyboard focus during continuous @ keyword entry and asynchronous loading, empty results or failure. Search changes SHALL reset pagination to page one.
#### Scenario: Continuous input
- **WHEN** a user types @ followed by multiple characters while results reload
- **THEN** the input remains visible and retains the full text without dismissing the keyboard
### Requirement: Ten customer pages with totals
Customer list responses SHALL contain no more than ten records and SHALL report totalCount and totalPages using the same search filters and access restrictions. Clients SHALL show current/total pages at the bottom with previous and next buttons; an empty result SHALL show 1/1.
#### Scenario: Sixteen pages
- **WHEN** 151 visible customers match the active query
- **THEN** the first page has ten customers and shows 1/16 and the final page contains one customer
#### Scenario: Restricted search totals
- **WHEN** an employee searches customers
- **THEN** totals include only matching customers currently visible to that employee
### Requirement: Non-member fields
Non-member customer forms and profiles SHALL hide membership number and expiry; saving a non-member SHALL clear both fields.
#### Scenario: Change to non-member
- **WHEN** a member with a number and expiry is changed to non-member
- **THEN** both inputs disappear and neither value is persisted on save
