# Design

## Context

The customer API returns an authorized, cursor-paginated directory with the existing ownership scopes.

## Goals / Non-Goals

Provide continuous alphabetical navigation with the current customer API.

## Decisions

- Follow the existing cursors internally, deduplicate by customer ID and present all loaded customers in one lazy list. Use the same authorized data for @ candidates.
- Use Android ICU's Simplified Chinese alphabetical index for pinyin initials and use # for names outside A–Z.
- Combine membership and keyword filters with the selected ownership scope. Only explicit membership values match the member or nonmember options.
- An index gesture tracks the letter under the finger and shows its bubble just to the left. Jump to the nearest available section at or after the selected letter, or to the last section at the end of the index.

## Risks / Trade-offs

Loading all pages delays the first render for very large directories. Scope changes cancel the previous load. The lazy list limits rendering to visible rows.
