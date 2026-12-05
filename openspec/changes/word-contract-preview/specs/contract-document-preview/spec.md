## ADDED Requirements

### Requirement: Word contract preview
The system SHALL allow authenticated contract maintainers to preview DOCX formatting and legacy DOC text without publishing attachments to an external service.

#### Scenario: Read an archived Word document
- **WHEN** a maintainer opens Word preview
- **THEN** the system fetches the protected attachment and displays DOCX content or clearly labelled legacy DOC text, retaining original download

#### Scenario: Replacement and failures
- **WHEN** an attachment changes or cannot be rendered
- **THEN** stale content is discarded and the new document loads or a download-oriented error is displayed

#### Scenario: Isolated document content
- **WHEN** a DOCX contains styles, links or external resources
- **THEN** preview cannot execute scripts, navigate the application or fetch external resources

### Requirement: Single line contract columns
The contract list SHALL provide sufficient column width and horizontal scrolling to keep field values on one line.

#### Scenario: Narrow window
- **WHEN** the contract columns exceed the available width
- **THEN** the table scrolls horizontally while dates, roles and departments remain on one line
