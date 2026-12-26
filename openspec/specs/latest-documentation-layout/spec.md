# latest-documentation-layout Specification

## Purpose
Record the current developer documentation structure following the December consolidation, with traceable historical references. The remaining original consolidation requirements document the October V1.3 cleanup and its recovery boundary; runtime behavior and later revisions are governed by their dedicated specifications.
## Requirements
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

### Requirement: Preserve current evidence before removing duplicates
The consolidation MUST preserve the current confirmation notes and planned interaction/acceptance design within the complete V1.3 document, without changing chapter 2 business rules or identifiers.

#### Scenario: Duplicate companion files are removed
- **WHEN** the standalone chapter, confirmation notes and interaction file are deleted
- **THEN** chapter 2 remains unchanged and the migrated notes, open questions and planned acceptance scenarios remain accessible as appendices

### Requirement: Keep references and validation truthful
Current Markdown file links MUST resolve to retained files, internal references MUST resolve to their anchors, and historical validation results SHALL be distinguished from the new consolidation checks.

#### Scenario: Earlier verification checked nine documents
- **WHEN** the current set contains six Markdown documents
- **THEN** the nine-document result is explicitly historical and new validation records the current six-document set without claiming runtime tests

### Requirement: Recoverable document-only cleanup
The change MUST delete only the ten inventoried obsolete or duplicate Markdown files, retain Git recovery history and placeholders, and leave Android, Web, Backend and prior OpenSpec artifacts unchanged relative to the synchronized dev baseline.

#### Scenario: Review the pull request
- **WHEN** backend-syz is compared with the synchronized dev baseline
- **THEN** the diff contains only docs and this OpenSpec change, and older documents remain recoverable from Git
