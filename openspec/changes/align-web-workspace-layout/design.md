## Context

CRM content uses full width and a bounded scroll area. Its prior CSS also overrode the unrelated workspace header. The contract detail dialog mixed generic form toolbars with attachment view actions.

## Goals / Non-Goals

Keep the shared header stationary. Flatten contract details into a metadata column and an attachment column, using a single dialog scroll viewport. Preserve the existing layout on unrelated dialog types and retain existing upload/download and validation behavior.

## Decisions

Only scroll the horizontal nav when its selected item is clipped; prevent active-link typography from changing nav widths. For attachment rows use one description column and one right-aligned action group; below the narrow breakpoint let rows stack with controls still aligned to the right. Include a pending file name and a clear option without moving the save group.
