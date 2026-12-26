## ADDED Requirements

### Requirement: Confirm assignments after Web personnel creation

The Web directory SHALL confirm the login name, organization, direct supervisor and roles returned by the server before reporting successful creation.

#### Scenario: Server returns a different organization

- **WHEN** a personnel creation response differs from the submitted assignment
- **THEN** the interface SHALL report an unconfirmed save and require a refresh before another personnel submission.

### Requirement: Locate bulk personnel validation errors

Bulk entry SHALL reserve a login name only after a row passes validation. CSV import errors tied to a record SHALL identify its original starting line.

#### Scenario: Invalid rows and blank lines

- **WHEN** an invalid row uses the same login name as a later valid row or a CSV record follows a blank line
- **THEN** the invalid row SHALL leave the login name available and the CSV error SHALL identify the line in the original file.

### Requirement: Distinguish organizations in personnel forms

The create and edit personnel forms SHALL identify organizations by their full organization paths.

#### Scenario: Teams share a name across departments

- **WHEN** the organization selector offers teams with identical names from different departments
- **THEN** each option SHALL show its parent path.
