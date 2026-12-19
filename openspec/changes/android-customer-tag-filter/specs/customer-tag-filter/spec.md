# Spec Delta

## Purpose

Help Android users browse the customers they can access through a searchable, alphabetically indexed contacts directory.

## ADDED Requirements

### Requirement: Customer search and filters
Entering @ SHALL show expandable groups of matching customers by contact. The filter menu SHALL offer authorized ownership scopes and membership states. Both filters SHALL apply to the directory and search candidates. Only visible membership values SHALL match explicit membership filters.

#### Scenario: Find a customer in a group
- **WHEN** a user enters @ and expands a contact group
- **THEN** the matching customers are shown in a short, independently scrollable list, the other groups remain available in the popup, and selecting a customer opens the profile

#### Scenario: Combine filters
- **WHEN** a user selects an ownership scope and a membership state
- **THEN** both the directory and candidates show only matching authorized customers

### Requirement: Alphabetical customer directory
The directory SHALL show one continuously scrolling list with headings for each initial and an A–Z index on the right. Chinese names SHALL use pinyin initials and names outside A–Z SHALL be grouped under #.

#### Scenario: Drag the alphabetical index
- **WHEN** a user drags along the index
- **THEN** a bubble to the left shows the current letter and the list jumps to its section or the nearest available section at or after it
- **AND** the bubble disappears when the user releases the index
