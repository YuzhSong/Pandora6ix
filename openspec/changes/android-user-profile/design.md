# Design

## Context

The Android "我的" screen is a Compose screen in `MainActivity.kt`. The current branch exposes employee `/me` data but has no Android CRM repository or customer DTO.

## Goals / Non-Goals

**Goals:**

- Reuse the existing warm cards, settings rows, typography, and navigation patterns.
- Add a stable customer-profile surface with personal and enterprise categories.
- Keep the UI honest when CRM data is unavailable.

**Non-Goals:**

- Do not add a CRM API, backend schema, local customer database, or Web changes.
- Do not invent customer records or make the empty state look populated.

## Decisions

- Use an in-app Compose overlay with a back action, matching the existing tag and review subpage behavior.
- Put the entry first in the settings card after the profile summary, making it the second visible button after the profile header action.
- Render category tabs and field group headings even without data, then show a single empty-state card. This preserves the information architecture for the later CRM transport integration.

## Risks / Trade-offs

- [Risk] Customer data cannot be shown until an Android CRM transport exists. -> The empty state explicitly communicates availability and avoids stale or fabricated records.
- [Risk] The phrase "用户档案" can be read as employee profile. -> The page labels its content as customer profiles and distinguishes personal and enterprise customers.
