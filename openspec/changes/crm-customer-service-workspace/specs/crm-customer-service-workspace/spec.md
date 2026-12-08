## ADDED Requirements
### Requirement: Structured customer followups
The current runtime SHALL store actual occurrence time, method, content, feedback, outcome, executor, recorder and optional next contact and customer activity association. Writes SHALL be idempotent by request ID and validate associated customer ownership.
#### Scenario: Record and retry a followup
- **WHEN** an authorized executor records a followup and retries the same request
- **THEN** exactly one record exists, its executor and recorder are traceable and a changed request with the same ID is rejected
### Requirement: Explicit business collection grants
Employees SHALL only access current assigned customers and explicitly granted business record collections. Every list, write and timeline source SHALL recheck enterprise, assignment and grants.
#### Scenario: Reassignment or revocation
- **WHEN** assignment or collection grants change
- **THEN** the old employee cannot read or write records, follow cursor links or use activity and entitlement identifiers to bypass authorization
### Requirement: Business timeline and next contact
The server SHALL paginate customer history from followups, activities, services and authorized dated orders by business occurrence time with stable ties and return recording time separately.
#### Scenario: Mixed history
- **WHEN** a manager filters a customer's timeline by record type
- **THEN** only matching authorized records are returned in stable order and undated orders remain available through orders
### Requirement: Entitlement service facts
The system SHALL retain entitlement definitions and append individual service facts with occurrence time, executor and result without inventing balance or deduction rules.
#### Scenario: Duplicate or cross customer service
- **WHEN** a service request is retried or references another customer's entitlement
- **THEN** the retry creates no duplicate and the cross customer reference is rejected
### Requirement: Customer detail workspace
Web SHALL provide explicit details, customer switching, grouped sections, aligned controls, responsive layout and retained list filters and position.
#### Scenario: Compare customers and return
- **WHEN** a manager opens multiple customers, switches tabs and closes the workspace
- **THEN** customer data does not leak between workspaces and the directory filters and pagination remain intact
### Requirement: Administrator-only Web entry
Web SHALL provide only the administrator application and require the ADMIN role. It SHALL NOT expose a separate employee customer-service login. Existing employee record authorization SHALL remain enforced by the server for mobile clients.
#### Scenario: A non-admin tries to log into Web
- **WHEN** a user without ADMIN authenticates through the Web login
- **THEN** Web rejects access and revokes the newly issued session token
#### Scenario: Legacy employee-Web URL
- **WHEN** a user opens the former service=customers URL
- **THEN** the ordinary administrator application is shown and the retired parameter is removed



### Requirement: Web uses consistent custom date and time fields
Web date and time entry SHALL reuse the existing custom calendar and styled selection controls rather than operating-system date/time inputs. Required values, form submission names and existing date constraints SHALL remain enforced. Customer table headers SHALL align uniformly whether they contain plain text or a filter control.

#### Scenario: Arranging contact with a date and time
- **WHEN** an administrator edits a contact-plan due time
- **THEN** the custom calendar and hour/minute selectors are displayed and the form submits the same local date-time value as before

#### Scenario: No customer activities are available
- **WHEN** the authorized activity request succeeds with no records
- **THEN** the form explains that this customer has no activity to associate and permits a followup without association


### Requirement: Customer and order import have distinct workflows
Customer import SHALL use one row per customer with profile and membership fields only. Mall purchases SHALL be imported from an explicitly selected existing customer's order section. Orders SHALL require explicit member-group confirmation, retain existing records and profile fields, reject conflicting order numbers, and use optimistic version checks. No automatic customer creation or assignment SHALL occur during order import.

#### Scenario: Import customer profiles
- **WHEN** a manager downloads the customer template
- **THEN** it contains profile fields and no order columns

#### Scenario: Append purchases to an existing customer
- **WHEN** a manager selects a mall member group and confirms its customer mapping
- **THEN** only new orders are appended to that customer while existing profile fields and allocation remain unchanged


### Requirement: Customer batch entry supports an editable table
Managers SHALL be able to fill multiple customer profiles directly in the customer import page and edit rows read from CSV using the same table. Users SHALL be able to add or remove rows up to the existing batch limit, with custom dropdowns and date controls. Blank rows SHALL be ignored and invalid populated rows SHALL block submission. Generated source IDs SHALL remain stable while editing. Import success or uncertain outcomes SHALL lock the current batch against resubmission.

#### Scenario: Enter multiple customer profiles without a file
- **WHEN** a manager fills customer rows and adds another row
- **THEN** valid nonempty rows are submitted in one batch and customers remain unassigned

#### Scenario: Correct an imported CSV row
- **WHEN** a manager selects a customer CSV and edits an invalid field in the preview table
- **THEN** validation is recalculated without requiring another file upload


### Requirement: Customer creation and profile details share one field model
Single-customer creation, manual batch entry and profile CSV import SHALL use the same customer/profile fields and validation. Creation SHALL exclude purchase logistics and aggregated mall statistics. Details SHALL display all authorized fields from the profile model, with the customer profile as the default section. Membership qualification fields SHALL be distinguished from individual entitlement/service records; business history SHALL be populated by separately recorded or imported events.

#### Scenario: Create and inspect a customer
- **WHEN** a manager creates a customer with contacts and membership fields
- **THEN** customer details open on the profile section and show the same saved fields without requiring an order


### Requirement: Customer management has shared module navigation and typography
The Web customer module SHALL provide a left module navigation and right workspace for customers, customer timeline, followups, activities, entitlements and batch import. Record workspaces SHALL identify the current customer and use the existing authorized APIs. Customer list filters and batch drafts SHALL persist when switching module views. Unsaved record changes and pending saves SHALL be guarded during navigation. Customer screens SHALL use shared typography and controls following system font scaling, and batch import SHALL omit redundant explanatory paragraphs while preserving error feedback.

#### Scenario: Browse customer records from module navigation
- **WHEN** a manager opens a record section and chooses a customer
- **THEN** that customer's permitted records are shown in the right workspace without creating new customer ownership rules

#### Scenario: Use a narrow window
- **WHEN** the customer module is opened in a narrow window
- **THEN** navigation remains usable and wide tables scroll within their own region


### Requirement: Management records are distinct from customer details
Administrator record pages SHALL query server-paginated records across authorized customers with customer, executor, date and type filters. They SHALL NOT reset the active customer to the first item of a customer-list page. Selecting a record SHALL open its customer's scoped detail. Profile editing SHALL preserve purchase history and use optimistic version validation. Potential duplicate profiles SHALL be flagged for review rather than silently merged.

#### Scenario: Switch from a customer to records
- **WHEN** an administrator navigates to a record page after inspecting a customer
- **THEN** the customer context remains available as an explicit filter and never silently changes to another customer

### Requirement: Contact plans remain separate from followup history
A contact plan SHALL retain due time, assigned executor, instruction, creator, version and PENDING, COMPLETED or CANCELLED status. Overdue SHALL be derived from pending due time. A followup's next-contact value SHALL create an arrangement without clearing an earlier pending plan when a later followup omits it. Plans SHALL NOT create approved tasks or send messages.

#### Scenario: Record a followup without another date
- **WHEN** a new followup omits next contact
- **THEN** existing pending contact plans remain visible until explicitly completed or cancelled

### Requirement: Web management and mobile execution are explicit
Web SHALL expose administrator management operations. Mobile SHALL expose only currently authorized customers, assigned plans and permitted service reporting. Executor and recorder SHALL remain distinct. Administrators SHALL only arrange and inspect work; service results SHALL be submitted by employees. Web SHALL not offer proxy-reporting forms and the server SHALL reject execution-result writes from ADMIN or FOUNDER actors.

#### Scenario: Employee loses authorization
- **WHEN** customer authorization is revoked or reassigned
- **THEN** mobile and per-customer record requests cannot continue accessing hidden data or reporting unauthorized work

### Requirement: Entitlement availability is independent of execution
Administrators SHALL configure and enable or disable entitlement definitions. Employees SHALL append individual service results only while the definition is enabled. Disabling SHALL retain readable usage history and idempotent replay of an existing result.

#### Scenario: A disabled entitlement has historical uses
- **WHEN** an employee views uses of an authorized disabled entitlement and attempts a new use
- **THEN** existing history remains available and the new use is rejected without a deduction

### Requirement: Coherent management workflow
Management SHALL distinguish customer access grants from contact arrangements. Contact presets SHALL include followup permission and remain individually editable. External arrangements SHALL support customer selection and creation. Record details SHALL identify the selected record. Module filters SHALL persist, and viewing a customer SHALL NOT silently change record scope. Membership qualification, configured entitlements and individual use results SHALL be distinguished without automatic balance rules.
#### Scenario: Arrange contact after granting access
- **WHEN** a manager saves an employee's customer authorization and chooses to continue
- **THEN** the same customer's contact arrangement opens with current permissions reloaded
#### Scenario: Browse and return to records
- **WHEN** a manager views a record/customer and returns or switches modules
- **THEN** the original scope, filters and pagination remain, with explicit controls for changing customer scope

### Requirement: Flat aggregate customer modules
External customer record modules SHALL show aggregate records without receiving the last viewed customer's identity as a filter. Customer details SHALL remain independent. The left module navigation SHALL be retained and the right title, controls and table SHALL share a flat content area without a whole-page nested card. Table borders SHALL remain.
#### Scenario: View a customer and switch to timeline
- **WHEN** an administrator views a customer's details and opens the external timeline
- **THEN** aggregate records are shown without that customer's ID filter

### Requirement: Customer horizontal timeline workspace
The customer module SHALL use a continuous white left navigation and a softly separated right workspace with white data surfaces, rather than transparent content over the page gradient or nested whole-page cards. The external timeline SHALL show customers as rows, a month/day horizontal axis, business event markers and a today line. Pagination SHALL apply to customers, preserving customers with no events. Events SHALL use occurrence time, retain record detail links, and honor enterprise and manager permissions. No sales, ownership or employee Web features SHALL be added.
#### Scenario: View a month across customers
- **WHEN** a manager selects a month and record type
- **THEN** each paged customer has its own row and matching dated events are placed on that month's horizontal axis without conflating recorder and service employee
