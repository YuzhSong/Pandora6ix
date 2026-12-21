## Why

The client workspace overrides the shared header geometry, so switching to CRM shifts global navigation. Contract metadata is squeezed beside a wide attachment area, and the two rows of attachment actions do not share an alignment.

## What Changes

- Give CRM and ordinary admin routes the same header geometry, preserving CRM's bounded workspace.
- Use a responsive column grid for contract details and align attachment controls as two rows with the same right edge.

## Capabilities

### Modified Capabilities

- `web-admin-shell`: shared navigation and responsive contract detail layout.

## Impact

Web admin only. No change to authorization, attachment files, or APIs.
