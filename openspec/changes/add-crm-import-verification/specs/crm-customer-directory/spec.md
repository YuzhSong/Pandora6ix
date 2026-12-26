## ADDED Requirements

### Requirement: Verify imported customers in the Web workspace

The Web workspace SHALL provide a read-only customer list with customer name, customer type, source, source customer identifier and import time. Successful imports SHALL offer a way to open the customer list.

#### Scenario: Verify an import result

- **WHEN** an administrator opens the customer list after an import
- **THEN** the list SHALL display the current enterprise's records in newest-first order.

### Requirement: Find customers by name or source identifier

The list SHALL allow authorized readers to search by a case-insensitive literal substring of the customer name or source customer identifier within their enterprise. List callers omitting the keyword SHALL retain existing behavior.

#### Scenario: Search and paginate

- **WHEN** a reader submits a keyword and requests another page
- **THEN** the backend SHALL return only matching entries for that search and reject a cursor from a different search.
