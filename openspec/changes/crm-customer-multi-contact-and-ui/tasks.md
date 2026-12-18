## 1. Backend: multi-contact data model and authority

- [ ] 1.1 Add Flyway migration creating `crm_customer_contact` table with indexes and migrating existing `owner_user_id` rows, plus `source_detail` column on `crm_customer`; verify migration applies on a fresh H2 database and `CustomerContactExpiryMigrationTests` still pass.
- [ ] 1.2 Add `CrmCustomerContactsCommand`/`ContactEntry` contracts and add `GET/PATCH /crm/customers/{id}/contacts` for multi-contact assignments and protect existing multi-contact assignments from replacement through the legacy single-contact endpoint; verify via a backend integration test that two contacts can be assigned and listed.
- [ ] 1.3 Enforce per-contact service instruction (non-blank) and future expiry in the assignment operation, while allowing an explicit empty list to revoke all contacts; verify with validation tests.
- [ ] 1.4 Refactor `CustomerRecordAccess` so read/write authority derives from the actor's active permitted contact rows, keeping full users unable to record as executor; verify existing `BusinessApiIntegrationTests` plus new multi-contact authorization tests pass.
- [ ] 1.5 Update `CrmCustomerService.list` mine/subordinates/assignment scoping and `detail/view/employeeView` to aggregate contacts and source detail; update `CustomerServiceWorkspace.context/timeline` to use the new authority; verify list/detail integration tests pass.
- [ ] 1.6 Update `Contracts.CrmProfileDetails`/`CrmCustomerCreate` and `saveDetails`/`normalizeDetails` for source detail and membership/order fields (add 手机号 to mall whitelist); verify profile field tests pass.
- [ ] 1.7 Update `openapi.json` and run the full backend test suite (`mvn test`) with no failures.

## 2. Data seeding

- [ ] 2.1 Add or extend a `deploy` script that writes customer follow-ups, activities, and mall order records into the default H2 database through backend APIs; verify by querying the customer timeline and record lists after seeding.

## 3. Android: customer workspace UI

- [ ] 3.1 Update `CustomerRepository` DTOs/methods for multi-contact assignment, assignment detail, source detail, membership/order fields, and follow-up/activity creation; verify with `CustomerModelsTest`.
- [ ] 3.2 Change scope labels (remove mine for employee; founder renames) and rename list title to '联系安排', show expiry deadline on cards, rename card action to '分配联系人' and make '联系人：XXX' open assignment detail; verify with a device/compose test or screenshot.
- [ ] 3.3 Update assignment screen for multi-employee selection with mandatory service instruction and add-to-existing behavior; verify a unit/compose test that blank instruction is blocked and existing contacts are retained.
- [ ] 3.4 Update new customer form for source '其他' input, six membership fields, and thirteen order fields; verify form payload via a unit test.
- [ ] 3.5 Remove '会员权益'/'时间轴' detail tabs and render timeline directly under customer profile; verify with a device/compose test.
- [ ] 3.6 Fix `CustomerProfileFields` so separators appear only between visible fields; verify the 票务-with-empty-contacts case produces no extra lines.
- [ ] 3.7 Add follow-up/activity creation UI in the detail sections, submitting via backend contracts and refreshing lists/timeline; verify a draft-to-payload unit test.

## 4. Web: allocation and field alignment

- [ ] 4.1 Update `CustomerAllocationDialog` and related flow to support multi-customer and multi-employee selection, show assignment detail, and require service instruction; verify with web tests.
- [ ] 4.2 Update `CrmCustomerDialog` for source '其他' input and the six membership / thirteen order fields; verify with web tests.
- [ ] 4.3 Run web type-check/build and confirm no failures.

## 5. Cross-module verification

- [ ] 5.1 Run `openspec validate crm-customer-multi-contact-and-ui --strict` and confirm the change is valid.
- [ ] 5.2 Run `:app:compileDebugKotlin` with JDK 21 (`F:\Android Studio\jbr`) and confirm BUILD SUCCESSFUL.
- [ ] 5.3 Run backend `mvn test` and web build together; confirm no cross-module regressions.
