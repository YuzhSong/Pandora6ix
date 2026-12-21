## Why

Nested personnel groups, individual cards and repeated actions make the same information hard to scan. The organization view buries names in a tree, and repeated boxes on workspace pages compete with the primary task.

## What Changes

- Make personnel a paginated, filterable grid; use a single details entry per row.
- Keep organization, account and lifecycle details and actions in the person detail dialog.
- Show organization paths as an ordered directory alongside the active organization's details.
- Flatten important-item containers to sortable rows and use consistent workspace gutters and section separators.

## Capabilities

### Modified Capabilities

- `web-admin-shell`: directory and row presentation on Web.

## Impact

Web UI only. Preserve role permissions, existing actions, API calls and ordering semantics.
