## Purpose

Defines the Web customer allocation dialog behavior after the multi-contact change: selecting multiple customers and employees, showing assignment detail, and requiring the service instruction, while keeping field alignment with the backend contract.

## ADDED Requirements

### Requirement: Multi-select customers and employees
The Web allocation flow SHALL allow selecting more than one customer and more than one employee in a single allocation operation, and SHALL submit them through the multi-contact contract.

#### Scenario: Allocate multiple employees to multiple customers
- **WHEN** a founder selects two customers and two employees and saves
- **THEN** each selected customer records both employees as contacts

### Requirement: Assignment detail and service instruction
The Web SHALL display the current contact assignments of a customer and MUST require a non-blank service instruction when adding or keeping a contact.

#### Scenario: Existing contacts shown
- **WHEN** a founder opens allocation for an already assigned customer
- **THEN** the existing contacts are shown and can be kept while new ones are added

#### Scenario: Blank service instruction blocked on web
- **WHEN** a founder leaves the service instruction blank and saves a contact
- **THEN** the save is rejected with a visible error

### Requirement: Field alignment
The Web customer dialog and allocation dialog SHALL expose the source '其他' specific input, the six membership fields, and the thirteen order fields, using the same identifiers as the backend.

#### Scenario: Other source input on web
- **WHEN** a user selects '其他' as source in the customer dialog
- **THEN** a specific-source input is shown

#### Scenario: Extended fields on web
- **WHEN** a user opens the customer dialog
- **THEN** the membership section shows the six membership fields and order information shows the thirteen order fields
