## ADDED Requirements

### Requirement: Template aligned customer interface
The customer directory, entry form and import preview SHALL use the twenty business fields supplied in the mall template and retain customer type, source, membership number, membership tier and email. Assignment and grants SHALL remain separate management controls in a dedicated dialog. The directory SHALL NOT offer organization grouping or department selection.

#### Scenario: Read and enter customer information
- **WHEN** a manager opens the directory, customer details, creation form or import preview
- **THEN** the five retained fields remain available, source identifier, legacy membership status, creation time and department controls are absent, and contact phone and membership expiry are not duplicated

#### Scenario: Compare customers
- **WHEN** a manager expands several customers on the same page
- **THEN** each detail remains open independently until explicitly collapsed or the list page changes

### Requirement: Customer directory filters and pagination
The directory SHALL support combined server-side customer type, source, membership tier, membership expiry and assignment filters across all pages. Pagination controls SHALL remain readable without overlapping at narrow widths.

#### Scenario: Combined filtering
- **WHEN** the manager changes any combination of filters
- **THEN** pagination restarts at page one, subsequent pages retain the same filters and results are restricted on the server

### Requirement: Mall workbook import
Web SHALL parse the supplied mall workbook columns, preview customer grouping and preserve member and order information without assigning imported customers.

#### Scenario: Multiple orders and blank rows
- **WHEN** a workbook contains several orders for the same user and phone plus formatted empty rows
- **THEN** preview groups the orders into one customer, ignores empty rows and preserves all supported values

#### Scenario: Invalid input
- **WHEN** identifiers, headers or rows are invalid or duplicate orders conflict
- **THEN** preview reports the issue without silently overwriting customer or order information

### Requirement: Central control and field grants
Founders and administrators SHALL have equal full customer management access. Employees SHALL only read assigned customers and explicitly granted fields.

#### Scenario: Restricted employee read
- **WHEN** an employee requests an assigned customer
- **THEN** the server returns only its name, service instruction and granted values, including individually authorized mall columns

#### Scenario: Revocation and bypass
- **WHEN** assignment is revoked or another customer or associated record endpoint is requested
- **THEN** old access is denied and ungranted information is not returned

#### Scenario: Recording and assignment are separate
- **WHEN** an authorized manager imports or records customers
- **THEN** they remain unassigned until an explicit later allocation, which records the recipient and field grants with version protection
