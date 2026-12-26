# customer-order-visibility Specification

## Purpose
Define consistent customer order visibility across historical and archived records, field-level authorization, retirement of obsolete grants, and Android directory state restoration.
## Requirements
### Requirement: Directory restoration
Android SHALL retain customer list position, search, scope and membership filter across detail navigation.

#### Scenario: Back navigation
- **WHEN** the user returns from a customer detail
- **THEN** restore the previous list index and offset for the unchanged query

### Requirement: Unified order visibility
The system SHALL read both embedded and archived orders within the same tenant and customer, preferring an archived order with the same number and excluding membership-only snapshots.

#### Scenario: Partial access
- **WHEN** a contact receives a subset of order fields
- **THEN** return only those fields in customer order rows and detail, and require permission for the date and each summary field displayed on the timeline

#### Scenario: Loss of access
- **WHEN** an assignment expires or is revoked
- **THEN** prior IDs and cursors cannot recover either source of customer data

### Requirement: Retired fields
Web, Android and the backend SHALL use matching assignment choices and retire activity records and unused counters without deleting historical data.

#### Scenario: Old contacts
- **WHEN** historical grants include retired fields
- **THEN** omit them from effective grants and deny employee access to their historical values
