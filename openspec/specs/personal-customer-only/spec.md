# personal-customer-only Specification

## Purpose
Define the personal-only CRM customer contract and the explicitly approved, backed-up retirement of obsolete company customer records while preserving shared business data and enterprise tenancy.
## Requirements
### Requirement: Personal customers only
CRM SHALL accept only personal customers across creation, edits, imports, search, assignments, follow-ups and orders. Clients SHALL omit customer type controls. Enterprise tenancy remains unchanged.

#### Scenario: Default and incompatible input
- **WHEN** a client omits the type or supplies the legacy personal value
- **THEN** the service stores a personal customer and rejects other type values without partial import

### Requirement: Controlled retirement
Migration SHALL enforce a single customer type without automatic deletion. Cleanup SHALL require a backup, scoped preview and explicit confirmation.

#### Scenario: Shared data
- **WHEN** a retired customer shares an event with a person or is referenced by a task
- **THEN** remove only the retired customer's links and exclusive records, preserving the task, shared event, people, tenant, departments and employees
