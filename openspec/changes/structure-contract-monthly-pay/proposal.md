## Why

Personnel contract imports currently place all pay information in the remuneration clause, leaving no usable numeric monthly rate. Document extraction can also capture a stray OCR digit after an employee phone or identity number.

## What Changes

- Store the confirmed monthly amount separately from the original remuneration clause.
- Propose a monthly amount from an explicit, unambiguous monthly term and allow correction before saving.
- Handle narrowly identified separated identity artifacts; leave ambiguous candidates unfilled for manual review.

## Capabilities

### New Capabilities

- `web-employment-contract-import`: Monthly pay and employee identity candidates during Web contract import and maintenance.

### Modified Capabilities

None.

## Impact

Web personnel creation and contract maintenance, employment contract API schemas, database migrations, and regression tests. Existing contracts retain their terms and no historic amounts are inferred.
