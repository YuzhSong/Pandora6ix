## Validation 2026-12-03
- Reproduced CrmMigrationTests failure: expected 17 shared migrations, found 19. CI run 46630707713 reports 195 tests, one failure and five dev2 context errors.
- Moved App V18/V19 SQL without changing normalized contents. Default and test configurations select shared plus App migrations. dev2 selects shared plus its isolated CRM migrations. App controller is excluded from dev2.
- Clean package run after location changes: BusinessApiIntegrationTests 136/136 passed; dev2 context errors remained because the controller profile patch was added while that run was executing.
- Final package run with -Dtest=!BusinessApiIntegrationTests: all remaining 59 tests passed, including dev2 CRM integration and both CRM migration paths. Build succeeded. Default profile business behavior is unchanged by the controller profile exclusion.
- Web npm ci, npm test (169 passed), npm run lint and npm run build passed. Build reports its existing large-chunk warning.
- python deploy/check-package.py passed real packaged startup, database migration, health and protected profile.
- OpenAPI verification: 91 operations; strict OpenSpec validation and git diff --check passed.
- Receiver tests: 11 total, 8 passed and 3 Linux-only cases skipped on Windows.
- Review, merge and cloud release verification pending. No cloud database changes performed during diagnosis.
