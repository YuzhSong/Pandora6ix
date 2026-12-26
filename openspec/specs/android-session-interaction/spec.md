# android-session-interaction Specification

## Purpose
Define safe Android session renewal, account-scoped review badges and task-form intent preservation.
## Requirements
### Requirement: Password change renews the correct session
Android SHALL retain a successful password change in a fresh authenticated session when saved login identity is available. An overlapping 401 for the token being renewed SHALL fail that request without clearing the renewal. Normal unauthorized requests SHALL still invalidate the session. Failed renewal SHALL clear the revoked session and return to login. Passwords SHALL NOT be persisted.

#### Scenario: Overlapping old-token response
- **WHEN** the password change succeeds and a concurrent old-token request returns 401 before login renewal finishes
- **THEN** the renewal completes without a global logout, and subsequent requests use the new token

#### Scenario: Renewal fails
- **WHEN** the password changes but new-password login fails or identity is missing
- **THEN** the old session is cleared and the app requests manual login

#### Scenario: Wrong current password
- **WHEN** the password endpoint rejects the current password
- **THEN** the existing session is retained and ordinary unauthorized handling remains active

### Requirement: Account scoped review badges
Pending review counts SHALL load only for authenticated users with review permission. Account switches and permission loss SHALL reset the badge; canceled or stale requests SHALL NOT publish a count to a different account.

#### Scenario: Account switch during request
- **WHEN** an old account's review request finishes after another account becomes active
- **THEN** its count is discarded

### Requirement: Preserve task form intent
Task exit detection SHALL include task kind together with every existing editable field. Untagged tasks SHALL remain valid according to the task-tags specification. Task detail screens SHALL load the full server detail before rendering complete recipients and labels.

#### Scenario: Only kind changed
- **WHEN** a user changes only personal versus delegated task kind then closes the form
- **THEN** the unsaved-change prompt appears

#### Scenario: Untagged task
- **WHEN** an otherwise valid task has no tags
- **THEN** the client allows it to be submitted

### Requirement: Stable startup session restoration
Android SHALL show one restoring-session state until the current session has been checked. A timeout, network error, server failure or malformed response SHALL preserve the stored session and show a stable retry state rather than the login form. Only an absent session or confirmed invalidated session SHALL show login. Cancellation SHALL propagate without publishing signed-out or successful state. Results from a superseded token SHALL NOT replace the current account or bind its owner. A queued session-expiration callback SHALL NOT sign out a subsequently authenticated session. Retry SHALL be explicit and SHALL NOT create an automatic loading/login loop. Diagnostic logs SHALL NOT contain tokens, passwords or response bodies.

#### Scenario: Temporary startup failure
- **WHEN** restoring an existing session encounters a network or server error
- **THEN** a retry state is shown with the stored session retained and no login form shown

#### Scenario: Profile request stalls
- **WHEN** the startup profile request stalls without a response
- **THEN** a 15-second total HTTP timeout ends the request and shows the retry state instead of an indefinite loading screen

#### Scenario: Session is actually expired
- **WHEN** the current authenticated request receives 401 and the API invalidates that session
- **THEN** the login form is shown once without automatic reauthentication

#### Scenario: Restore is canceled
- **WHEN** the restore coroutine is canceled
- **THEN** it does not publish a user or signed-out result

#### Scenario: New login replaces an old request
- **WHEN** the token changes before a restore result or queued expiration callback is delivered
- **THEN** the old result cannot bind the owner or sign out the replacement login

#### Scenario: Retry succeeds
- **WHEN** a user retries after connectivity recovers
- **THEN** the current session is restored and the home screen is shown without requesting the password again

#### Scenario: Theme content changes after authentication
- **WHEN** account-specific theme content is recomposed or replaced after session restoration succeeds
- **THEN** application-level authentication remains ready and does not enter startup loading or request another restore for that same authenticated account
