## ADDED Requirements
### Requirement: Independent test hashing cost
The backend SHALL default to BCrypt cost 12 and SHALL allow isolated tests to select cost 4 while preserving authentication behavior and existing assertions.
#### Scenario: Production default
- **WHEN** no hashing cost override is configured
- **THEN** new password hashes use BCrypt cost 12
#### Scenario: Isolated integration tests
- **WHEN** test resources configure hashing cost 4
- **THEN** integration tests use BCrypt cost 4 and retain all existing business assertions

### Requirement: Deploy only affected cloud artifacts
The dev deployment workflow SHALL run on pushes affecting backend, web, deploy or its own workflow file, and SHALL retain manual dispatch.
#### Scenario: Android or documentation only
- **WHEN** a dev push only changes Android, documentation or OpenSpec files
- **THEN** no cloud deployment workflow is triggered
#### Scenario: Backend or web change
- **WHEN** a dev push changes backend or web files
- **THEN** the cloud deployment workflow runs its existing verification gates
