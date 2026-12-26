## ADDED Requirements

### Requirement: Company and hierarchy bounded customer reads
The backend SHALL allow founders to read all customers within their enterprise, employees to read their own assigned customers, and management roles to additionally read customers owned by currently managed lower-rank users according to ScopeService. Lists, profile details, service records, order details and timelines SHALL share this boundary. Read access SHALL NOT confer write or assignment authority.

#### Scenario: Manager reads indirect subordinate customer
- **WHEN** a department manager requests a customer owned by a lower-rank member of a child team
- **THEN** the customer is readable with its actual owner and existing field restrictions.

#### Scenario: Same rank or other company
- **WHEN** a user requests a same-rank colleague's customer or any customer from another enterprise
- **THEN** the request does not disclose that customer's existence or content.

#### Scenario: Staff transfers
- **WHEN** an owner transfers outside the manager's organizational subtree
- **THEN** subsequent requests no longer return that customer to the former manager.

### Requirement: Founder-controlled field visibility
For non-founder business users, the backend SHALL return customer name, owner identity and service instructions plus only explicitly granted profile fields, mall fields and record collections. Managers SHALL remain bounded by the customer's grants. Search, filters, pagination and notifications SHALL NOT expose hidden information. Dedicated ADMIN-only console accounts retain their existing maintenance reads; adding ADMIN to a business user SHALL NOT bypass the business access boundary or confer allocation rights.

#### Scenario: Hidden field filter
- **WHEN** a non-founder submits a filter or search that would probe an ungranted customer property
- **THEN** the server rejects the filter or limits search to permitted properties without leaking matches.

### Requirement: Founder-only customer allocation
Only current FOUNDER actors SHALL assign, reassign, revoke or change customer field grants through any endpoint. Android and Web SHALL hide allocation controls from other users; servers SHALL independently reject forged requests, including requests from ADMIN-only identities.

#### Scenario: Forged allocation from manager
- **WHEN** a manager or ADMIN-only user directly posts customer owner or visible-field changes
- **THEN** the server rejects the mutation and preserves the existing owner and grants.
