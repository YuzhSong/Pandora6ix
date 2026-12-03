## ADDED Requirements

### Requirement: Import customer contact and membership details

The Web import SHALL accept the existing four-field CSV and an extended template with optional contact name, phone, email, membership number, tier, status and expiry date. The backend SHALL preserve valid optional data and identify invalid input by CSV line.

#### Scenario: Import an existing four-column customer file

- **WHEN** an administrator uploads a valid legacy file
- **THEN** the customer profiles SHALL be created with empty optional details.

#### Scenario: Review imported details

- **WHEN** an authorized administrator or founder opens a customer profile with imported details
- **THEN** the detail SHALL display the contact and membership fields for that customer.
