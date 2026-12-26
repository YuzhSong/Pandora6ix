## ADDED Requirements

### Requirement: Recognizable customer cards and actions
Android CRM SHALL render customer entries as filled, theme-bordered whole-card actions with distinct name, membership, owner and detail affordances. Search, refresh, pagination, linked customer navigation and record actions SHALL have visible button boundaries, readable labels and disabled feedback instead of relying on standalone action text.

#### Scenario: Opening a customer from task detail
- **WHEN** a task has an accessible customer reference
- **THEN** its linked-customer entry has a filled or outlined theme surface, an icon, a clear label and a touch target of at least 48dp while retaining the existing navigation callback.

#### Scenario: Customer list card
- **WHEN** customers are loaded
- **THEN** every card separates name, optional membership tier and actual owner, exposes a detail affordance, and opens the same customer when any non-nested part of the card is clicked.

### Requirement: Clear founder allocation controls
The founder allocation UI SHALL visibly separate customer selection, owner selection, service instruction and field grants. Candidate and selection rows SHALL expose full-row touch targets and selected/checked semantics with both text and visual indicators; nested radio or checkbox indicators SHALL NOT fire duplicate changes. Actions SHALL wrap or stack rather than overflow narrow windows.

#### Scenario: Selecting granted information
- **WHEN** a founder taps the label or indicator of one grant option
- **THEN** that option toggles exactly once, its checked state is visible and accessible, and all other grant values remain unchanged.

#### Scenario: Selecting one responsible employee
- **WHEN** the founder selects a different responsible employee
- **THEN** one row becomes selected and the previous row becomes unselected, preserving the existing single-owner assignment payload.

### Requirement: Theme and state consistency
All CRM controls SHALL derive colors, typography, spacing and shapes from the current Pandora theme. Cartoon themes SHALL retain their stronger dark outlines. Loading, empty, failure and detail states SHALL retain opaque page backgrounds and readable bounded actions. Large text and 320dp-wide content SHALL avoid overlapping or clipped action labels.

#### Scenario: Theme changes
- **WHEN** the same customer list, linked-customer entry or allocation form is rendered in any supplied theme
- **THEN** surfaces, action colors and outlines follow that theme without hardcoded page colors or changing customer authorization behavior.

#### Scenario: Backend unavailable
- **WHEN** a customer request fails
- **THEN** the page displays a distinct error panel and bounded retry action without exposing the underlying My page or discarding unrelated form selections.
