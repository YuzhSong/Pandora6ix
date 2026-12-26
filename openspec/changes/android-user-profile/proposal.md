# Proposal

## Why

The Android app has no place to review customer information already managed by the web client. A profile entry under "我的" gives staff a mobile location for personal and enterprise customer records.

## What Changes

- Add a "用户档案" entry as the second action in the Android "我的" list.
- Add personal and enterprise customer categories and a customer detail view matching the fields visible in the web customer directory.
- Show an explicit empty state when no customer records are available to Android.

## Capabilities

### New Capabilities
- `android-customer-profiles`: Browse personal and enterprise customer profiles in Android.

### Modified Capabilities

## Impact

- Android `MainActivity.kt` UI only.
- No API, backend, database, or Web changes. Current Android branch has no CRM customer data source, so records are not fabricated.
