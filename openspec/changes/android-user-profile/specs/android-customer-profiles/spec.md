# Spec Delta

## Purpose

Provides Android users with a consistent customer-profile entry for reviewing personal and enterprise customer information that is managed by the product.

## ADDED Requirements

### Requirement: Customer profile entry
The Android "我的" screen SHALL show a "用户档案" entry as its second action and SHALL open the customer profile view when selected.

#### Scenario: Open customer profiles
- **WHEN** the user selects "用户档案" from "我的"
- **THEN** Android opens the customer profile view without leaving the app

### Requirement: Personal and enterprise categories
The customer profile view SHALL distinguish personal customers from enterprise customers and SHALL present the web-defined customer identity, source, owner, department, contact, and membership fields when values are available.

#### Scenario: View customer categories
- **WHEN** the customer profile view is displayed
- **THEN** the user can identify the personal and enterprise customer categories and the selected category's supported fields

### Requirement: Empty customer state
When Android has no customer records available, the customer profile view SHALL show an explanatory empty state and SHALL NOT display fabricated customer data.

#### Scenario: No CRM data source
- **WHEN** the app cannot load customer records
- **THEN** the view shows an empty state and retains the personal and enterprise category navigation
