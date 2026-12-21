## ADDED Requirements

### Requirement: Store confirmed monthly contract pay

The Web contract import and edit flows SHALL allow an optional numeric monthly pay amount in yuan and keep the original remuneration clause separately. Monthly pay SHALL allow zero and up to two decimal places. Historical contracts without a confirmed amount SHALL remain unspecified.

#### Scenario: Import an explicit monthly amount

- **WHEN** an administrator imports a contract with one unambiguous monthly amount
- **THEN** the Web form proposes that numeric amount and lets the administrator verify or correct it before persisting the personnel contract
- **AND** the original remuneration clause remains independently available

#### Scenario: No unambiguous monthly amount

- **WHEN** pay is hourly, is expressed as a range or conflicting monthly amounts, or is absent
- **THEN** the form does not infer a numeric monthly amount

### Requirement: Bound extracted employee identity candidates

The Web importer SHALL limit identity candidates to the employee header and SHALL NOT autofill a malformed value containing an ambiguous trailing digit. A separated trailing OCR artifact MAY be dropped only when the preceding value independently validates as a complete mainland mobile or a checksum-valid resident ID.

#### Scenario: Separated artifact after mobile

- **WHEN** the contract text contains a complete mainland mobile number followed by a space and one stray numeral 2
- **THEN** only the complete number is proposed for administrator review

#### Scenario: Ambiguous artifact

- **WHEN** an extra digit is attached without a separator or the underlying candidate does not validate
- **THEN** that candidate is left unfilled for manual entry
