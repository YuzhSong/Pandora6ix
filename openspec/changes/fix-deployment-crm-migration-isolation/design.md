## Context
Shared migrations V1–V17 are used by the deployed App and isolated dev2 CRM. App now adds V18/V19; dev2 already has different V18–V21 and a different crm_customer schema.
## Goals / Non-Goals
Restore CI and preserve both database histories. No business schema or feature changes.
## Decisions
Move App V18/V19 unchanged into db/app. Default Spring configuration discovers db/migration plus db/app; dev2 keeps db/migration plus db/crm. Existing migration names, versions and SQL checksums remain unchanged. Update the direct App migration test to select both locations. The dev2 migration test continues to assert exactly 17 shared migrations before its four CRM migrations.
Renumbering dev2 migrations would invalidate existing isolated database histories and would not resolve incompatible crm_customer definitions.
## Risks / Trade-offs
Manual Flyway callers must select db/app when testing the App path; cover this with the migration regression and packaged-runtime verification. Maven resources can retain moved files in target; use clean package.
## Migration Plan
Run clean package, OpenAPI verification, Web checks, package smoke test and strict validation. Release through the existing reviewed workflow. No database edits or restore are needed.

App CRM controller is excluded from dev2 to prevent duplicate controller bean names and route mappings; isolated dev2 retains its existing controller. Test configuration explicitly mirrors the default migration locations.
