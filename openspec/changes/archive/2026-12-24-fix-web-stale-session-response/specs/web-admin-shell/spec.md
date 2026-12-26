## ADDED Requirements

### Requirement: Unauthorized responses apply to the originating Web session

The Web API client SHALL invalidate a session on an authenticated 401 response only if the request's access token still matches the current access token. A 401 for a replaced session SHALL be reported as a cancelled request.

#### Scenario: An earlier request returns after another login
- **WHEN** a request using an earlier token returns 401 after the current session has changed
- **THEN** the new session remains active and the earlier request is treated as cancelled

#### Scenario: Current session expires
- **WHEN** an authenticated request returns 401 while its token is still current
- **THEN** the client clears the current session and reports the authorization failure
