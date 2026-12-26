## ADDED Requirements

### Requirement: Establish the foreground notification baseline after a successful fetch

Android foreground polling SHALL initialize its historical notification baseline on the first successful fetch. A failed fetch SHALL leave the baseline pending and retry at the configured interval.

#### Scenario: Initial notification fetch fails
- **WHEN** the first poll fails and a later poll succeeds with pre-existing unread notifications
- **THEN** the successful poll establishes the baseline without announcing those notifications

#### Scenario: First successful poll is empty
- **WHEN** a successful empty poll establishes the baseline and a later poll returns a new eligible notification
- **THEN** the new notification is announced according to the user's settings
