## ADDED Requirements

### Requirement: Customer allocation inside delegated task creation
The existing Android delegated-task form SHALL expose optional customer allocation only to founders, with customer selection, exactly one explicitly selected customer owner from valid task recipients, and field-level grants. Other users SHALL retain ordinary task creation without allocation controls. A customer task SHALL persist a customer reference without copying protected customer fields into task descriptions, notifications or approval snapshots.

#### Scenario: Founder creates a visit task
- **WHEN** a founder selects a customer, a receiving employee, phone visibility, dates and visit content and submits
- **THEN** the selected employee receives the ordinary delegated task and the customer allocation with only the selected field grant.

#### Scenario: Multiple recipients
- **WHEN** a founder creates a customer task with multiple receiving employees
- **THEN** the form requires an explicit single customer owner and does not automatically disclose customer details to other recipients.

#### Scenario: Non-founder forges customer payload
- **WHEN** a non-founder adds allocation data to a create, edit, repeat or approval request
- **THEN** the backend rejects the unauthorized mutation without changing customer ownership or grants.

### Requirement: Atomic and idempotent task allocation
Effective task dispatch and customer assignment SHALL commit atomically after validating current authority, enterprise, recipients, field whitelist and customer version. Existing idempotency keys SHALL cover both operations. Pending approval SHALL NOT allocate customers before effective dispatch.

#### Scenario: Task creation fails
- **WHEN** customer allocation is valid but the task fails validation or persistence
- **THEN** neither task nor customer assignment changes persist.

#### Scenario: Retry after uncertain response
- **WHEN** the client retries the same dispatch with the same idempotency key
- **THEN** one task and one effective allocation are returned without duplicate notifications or version increments.

### Requirement: Ordinary task calendar and lifecycle integration
Customer tasks SHALL use existing task dates, times, recipients, primary tag colors, status, review, notifications and year/month/week/day display rules. Repeated instances SHALL retain the customer reference. Editing, completion, cancellation and deletion SHALL follow ordinary task rules and SHALL NOT implicitly revoke customer allocation. Customer detail access SHALL always revalidate current grants.

#### Scenario: Calendar task rendering
- **WHEN** a customer meeting is effectively dispatched to an employee
- **THEN** its assigned employee, time and content appear wherever the ordinary task visibility rules permit, and the employee can open currently granted customer information.

#### Scenario: Customer access revoked while task remains
- **WHEN** customer ownership or field permissions change after a task is dispatched
- **THEN** the task retains its ordinary lifecycle while customer links enforce the new scope and no old protected profile snapshot is exposed.
