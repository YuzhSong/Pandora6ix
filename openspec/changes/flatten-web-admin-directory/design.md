## Context

The current personnel directory renders expandable groups of cards plus an alternative wide table. The same row actions appear repeatedly. The separately maintained organization tree has progressively indented controls.

## Decisions

Reuse the paginated table as the only personnel list and move row actions into the existing dialog without broadening permissions. On small screens keep the detail action available without horizontal scrolling. List organizations in hierarchy order with explicit paths; keep detail and organization CRUD unchanged. Flatten important-item rows without modifying drag, keyboard-accessible reordering buttons or save behavior.
