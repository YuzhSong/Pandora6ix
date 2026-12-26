## ADDED Requirements
### Requirement: Independent CRM migration discovery
The backend SHALL discover shared migrations and exactly one CRM migration family for each runtime profile, preserving SQL names and checksums.
#### Scenario: Default App startup
- **WHEN** the default application starts or upgrades a V17 database
- **THEN** shared V1–V17 and App V18/V19 migrations execute without loading dev2 CRM migrations
#### Scenario: Isolated dev2 startup
- **WHEN** dev2 starts or upgrades its V17 database
- **THEN** shared V1–V17 and dev2 V18–V21 execute without loading App migrations
