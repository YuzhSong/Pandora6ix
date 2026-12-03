## Why
The dev deployment fails after App CRM migrations V18/V19 collide with the isolated dev2 CRM V18/V19. Restore independent migration discovery while retaining applied SQL checksums.

## What Changes
- Separate App-only migrations from the shared V1–V17 baseline.
- Select shared plus App migrations by default, and shared plus isolated CRM migrations for dev2.
- Verify both migration paths and the deployment package.

## Capabilities
### New Capabilities
- `crm-migration-isolation`: Independent discovery of App and dev2 database migrations.
### Modified Capabilities

## Impact
Backend Flyway locations and migration tests; no business API or SQL content changes.
