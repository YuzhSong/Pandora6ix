## Purpose

Defines how customers are assigned to multiple employees as contacts, how per-contact field grants and expiry are stored and inspected, and how read/write authority is derived from a user's active contact assignments.

## ADDED Requirements

### Requirement: Multiple contacts per customer
The system SHALL allow a founder to associate more than one active employee as contacts of the same customer, and SHALL allow an employee to be a contact of more than one customer. Each contact MUST carry its own visible fields, service instruction, and future expiry time.

#### Scenario: Assign two contacts to one customer
- **WHEN** a founder submits a customer contact assignment containing two employees with future expiries and non-blank service instructions
- **THEN** both employees are recorded as contacts of that customer and the customer's assignment detail lists both

#### Scenario: Same employee contacts multiple customers
- **WHEN** a founder assigns the same employee as a contact of two different customers
- **THEN** both customers record that employee as a contact independently

### Requirement: Assignment detail can be viewed and extended
The system SHALL expose the current contact assignments of a customer, and a subsequent assignment submission MUST be able to retain existing contacts while adding new ones.

#### Scenario: Open assignment detail from a customer card
- **WHEN** a founder or full CRM administrator requests the contact assignments of a customer
- **THEN** the system returns every contact with user identity, visible fields, service instruction, and expiry

#### Scenario: Non-full users see only their permitted contact rows
- **WHEN** an employee assigned to a customer reads contact assignments, or a manager without their own assignment reads them for subordinates
- **THEN** the employee receives only their own contact row and the manager receives only rows for active in-scope subordinates
- **AND** field and record permissions are derived only from those permitted rows

#### Scenario: Add another employee without removing existing contacts
- **WHEN** a founder submits an assignment that includes an existing contact unchanged plus one new contact
- **THEN** both the existing and the new contact remain assigned

#### Scenario: Legacy single-contact client cannot replace several contacts
- **WHEN** the legacy single-contact endpoint receives an update for a customer with several active contacts
- **THEN** the operation returns a conflict and preserves all current contact assignments

### Requirement: Service instruction is mandatory for a contact
The system MUST reject an assignment that adds or keeps a contact whose service instruction is blank, and MUST allow an explicit empty assignment to revoke all contacts.

#### Scenario: Blank service instruction rejected
- **WHEN** a founder submits a contact with an empty service instruction
- **THEN** the assignment is rejected with an error requiring a service instruction

#### Scenario: Revoke all contacts
- **WHEN** a founder submits an explicit empty contact list for a customer
- **THEN** all contacts of that customer are removed and no service instruction is required

### Requirement: Future expiry required per contact
The system MUST reject any contact whose expiry is not later than the current time.

#### Scenario: Expired or missing expiry rejected
- **WHEN** a founder submits a contact with a past or missing expiry
- **THEN** the assignment is rejected with an error requiring a future expiry

### Requirement: Authority derives from active contact assignment
For non-full users, the system SHALL grant read access to a customer only when the actor is an active, unexpired contact of that customer, and SHALL grant write access to follow-ups, activities, and service records only when the actor is such a contact and holds the corresponding field grant. A full user SHALL NOT be permitted to record services as another user's executor.

#### Scenario: Contact with grant can read and record
- **WHEN** an employee is an unexpired contact of a customer with the follow-ups grant and records a follow-up for that customer
- **THEN** the follow-up is accepted and attributed to that employee

#### Scenario: Non-contact cannot read
- **WHEN** an employee who is not a contact of a customer requests that customer's detail
- **THEN** the request is rejected as not found

#### Scenario: Expired contact loses access
- **WHEN** an employee's contact assignment for a customer has expired and the employee requests that customer's detail
- **THEN** the request is rejected as not found

#### Scenario: Full user cannot record as executor
- **WHEN** a founder attempts to submit a follow-up as an executor for a customer
- **THEN** the submission is rejected

### Requirement: Customer list scoping by contacts
The customer list 'mine' scope SHALL return customers where the actor is an active contact; the 'subordinates' scope SHALL return customers where any managed employee is an active contact. The full user scope SHALL return all customers regardless of contacts.

#### Scenario: Mine scope returns contact customers
- **WHEN** an employee requests the customer list with scope 'mine'
- **THEN** only customers where that employee is an active contact are returned

#### Scenario: Subordinates scope returns subordinate contacts
- **WHEN** a manager requests the customer list with scope 'subordinates'
- **THEN** customers where a managed employee is an active contact are returned
