# customer-contact-uniqueness Specification

## Purpose
Define tenant-scoped uniqueness of customer phone and nonblank email, including conflict handling for edits, imports, concurrent writes and legacy migration.
## Requirements
### Requirement: Tenant scoped contact uniqueness
The system SHALL allow identical names and enforce independent uniqueness of phone, nonblank trimmed case-insensitive email and the existing source plus customer number within one tenant.

#### Scenario: Creating and editing
- **WHEN** another customer owns the phone or normalized email
- **THEN** reject the write with the conflicting fields on Web and Android, without an override

#### Scenario: Self and isolation
- **WHEN** contact values belong only to the edited customer or another tenant, or multiple customers omit email
- **THEN** allow the write if other validations pass

#### Scenario: Import and concurrent writes
- **WHEN** a contact conflicts within a batch or with another committed write
- **THEN** reject the entire batch with affected rows and fields and enforce uniqueness in storage even under concurrency

#### Scenario: Historical duplicates
- **WHEN** a duplicate exists before migration
- **THEN** report affected IDs in a read-only audit and block upgrade without merging or removing records
