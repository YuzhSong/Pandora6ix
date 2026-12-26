## ADDED Requirements

### Requirement: Customer profile entry and ownership scopes
Android SHALL label the existing My-page entry and its destination 「客户档案」 and retain the entry for every business employee. Founders SHALL default to all company customers. Other employees SHALL default to 「我负责的客户」. Management roles SHALL additionally expose 「下属负责的客户」, while bottom-level employees SHALL NOT expose that scope. Capabilities SHALL refresh after identity or organization changes.

#### Scenario: Employee without assigned customers
- **WHEN** an employee opens customer profiles without any customer allocation
- **THEN** the entry remains available and its list shows a truthful empty state without unrelated customers.

#### Scenario: Promotion and demotion
- **WHEN** an employee becomes a management role, or a manager loses that role, and the session capabilities refresh
- **THEN** the subordinate scope appears or disappears accordingly and previously loaded inaccessible customers are cleared.

### Requirement: Web-aligned authorized customer details
Android SHALL load production CRM cursor-paged customers, show their actual company owner, and render only server-authorized customer, membership, mall order and service-record fields. Loading errors SHALL offer retry; account, query and permission changes SHALL clear stale data.

#### Scenario: Flat subordinate customer list
- **WHEN** a manager selects subordinate customers spanning direct and indirect subordinates in different teams
- **THEN** customers appear as a flat customer-level sorted and paginated list with actual owners, without requiring department or team expansion.

#### Scenario: Membership priority across pages
- **WHEN** customers include 金卡、银卡、年卡、演出年卡 and other or unset membership tiers and the viewer can read those tiers
- **THEN** the server sorts the complete authorized result by that exact tier order before pagination, puts unknown and unset tiers last, and breaks ties stably by name and ID; ungranted tiers are treated as unknown to prevent hidden-field disclosure.

#### Scenario: Subordinate customer details
- **WHEN** a manager opens a subordinate-owned customer whose grant includes phone but excludes mall addresses
- **THEN** the details identify the actual employee owner and display the allowed phone without requesting or rendering hidden mall addresses.

#### Scenario: Revoked customer
- **WHEN** a previously visible customer is reassigned outside the viewer's scope
- **THEN** reopening or refreshing the customer removes the old details and displays access loss without preserving customer data in another task view.

#### Scenario: Backend unavailable on customer destination
- **WHEN** a user opens customer profiles or a customer detail and the backend is unavailable or has not yet deployed the new contract
- **THEN** the customer destination exclusively replaces the previous page, provides an opaque theme background for loading and retry states, and permits returning without displaying or interacting with the underlying My page.
