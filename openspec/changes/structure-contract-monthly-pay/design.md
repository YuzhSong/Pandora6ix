## Context

PDF and Word extraction already converge on the same Web text parser; personnel creation and contract maintenance share form fields. The server already stores the remuneration clause with the contract.

## Goals / Non-Goals

- Persist a nullable exact decimal monthly rate and expose it through the existing Web contract API.
- Keep permission checks, attachment behavior, original remuneration text, and Android contract summary unchanged.
- Do not migrate historical free text, infer other pay periods or exchange currencies, or repair ambiguous OCR digits.

## Decisions

- Add a decimal(12,2) contract field with a nonnegative check in both CRM schema migration paths. Continue to use the existing mutation/version transaction.
- Omitted pay preserves existing values on edit for older clients; a separate explicit clear flag permits the Web editor to reset the value.
- Match explicit monthly terms in remuneration clauses. Extract identities from bounded labeled values, discard a separated trailing 2 only for a complete mobile or checksum-valid ID; on ambiguous input leave it for review.

## Risks / Trade-offs

- Contract templates with unusual wording or multiple pay amounts may require manual entry instead of an unreliable guess.
- An OCR digit attached to the number without a separator cannot safely be distinguished and will not be auto-repaired.
