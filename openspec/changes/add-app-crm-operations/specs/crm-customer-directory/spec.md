## ADDED Requirements

### Requirement: Maintain customer profiles across clients

Company administrators and founders SHALL be able to create customer profiles in their enterprise and edit the name and customer type with an expected version. Manual creation SHALL share the source identifier uniqueness rule used by import.

#### Scenario: Save customer changes

- **WHEN** an authorized caller edits an existing customer with its current version
- **THEN** the system SHALL persist the changes, advance the version and keep the source identity.

#### Scenario: Save a duplicate or stale customer

- **WHEN** an authorized caller creates an existing source identity or edits with a stale version
- **THEN** the system SHALL reject the request and retain the stored customer.

### Requirement: Record customer activities and service fulfillment

Company administrators and founders SHALL be able to create and page through activities, benefits and services for their enterprise's customers. A caller SHALL be able to change a benefit or service between pending and completed with an expected version. Completion SHALL carry a timestamp and reopening SHALL clear it.

#### Scenario: Complete a service

- **WHEN** an authorized caller marks a pending service completed using its current version
- **THEN** the record SHALL show the completed status and completion time on subsequent reads.

#### Scenario: Validate the customer relationship

- **WHEN** the caller lacks the required role or targets a record outside the scoped customer
- **THEN** the backend SHALL deny the operation and withhold the record.
