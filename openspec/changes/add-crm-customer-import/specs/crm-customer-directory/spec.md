## ADDED Requirements

### Requirement: Preview customer imports in the Web workspace

The Web workspace SHALL allow an administrator to download a CSV template, select a UTF-8 CSV file, preview rows with their original file line numbers, and review validation errors before submission. The administrator SHALL be able to correct fields in the preview or remove rows from the pending batch. The workspace SHALL validate the revised batch and preserve original line numbers.

#### Scenario: A CSV row contains invalid data

- **WHEN** a row is missing a required customer field or duplicates another row
- **THEN** the workspace SHALL identify the file line and prevent submission until the affected rows are corrected or removed from the batch.

#### Scenario: An existing customer is detected by the backend

- **WHEN** the backend reports an existing customer at an original file line
- **THEN** the workspace SHALL keep the conflict visible until the row changes its source identity or is removed from the pending batch.

### Requirement: Import an atomic batch of customer records

The backend SHALL accept at most 100 customer rows from a company administrator. Each row SHALL contain a name, personal or enterprise type, source, and a source customer identifier. The backend SHALL validate each row, enforce uniqueness within the enterprise and source, and commit the whole batch or none of it. Successful imports SHALL record an audit event with the operator and the number of records.

#### Scenario: An existing customer appears in a new batch

- **WHEN** an import contains a customer with an existing normalized source identifier for the same source
- **THEN** the backend SHALL identify the input row and preserve all existing data without inserting any rows from that batch.

#### Scenario: Concurrent imports contain the same customer

- **WHEN** two valid batches with the same normalized source identifier are submitted concurrently for one enterprise
- **THEN** only one batch SHALL commit and record a success audit event, and no row from the rejected batch SHALL be stored.

### Requirement: Read imported customers across clients

The backend SHALL provide a paginated customer list and customer detail to company administrators and founders. Reads SHALL be scoped to the authenticated enterprise.

#### Scenario: An authorized client reads a new customer

- **WHEN** an authorized caller queries their own enterprise after a successful import
- **THEN** the customer SHALL be available in the list and through its detail identifier.

#### Scenario: A caller requests unavailable customer data

- **WHEN** a caller lacks the required role or seeks a record from a different enterprise
- **THEN** the backend SHALL withhold the record.
