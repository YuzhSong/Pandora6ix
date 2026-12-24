## MODIFIED Requirements

### Requirement: One current main document per subject
The documentation SHALL provide one current entry per topic, distinguish runtime profiles and historical evidence, and retain the five dated design and validation files at their original paths. The requirements and testing directories SHALL each have a single current report. The dated requirements path SHALL link to the complete historical body and appendices in Git. The meetings directory SHALL remain empty until minutes exist.

#### Scenario: Readers locate the latest documents
- **WHEN** a reader opens the docs index
- **THEN** the index links to the current functional, API, architecture, data, UI, verification and collaboration references, as well as the dated API0.1, A0.2, DB0.2, V1.3 and V1.3 validation baseline

#### Scenario: A reader evaluates release evidence
- **WHEN** a reader compares the functional and nonfunctional results
- **THEN** the report identifies the tested versions, preserves historical failures and separates measured results from pending device checks

#### Scenario: A developer starts the system
- **WHEN** a contributor follows the root guide
- **THEN** they can locate the prerequisites, initialization, module checks, deployment boundary and the source of each API contract without production credentials
