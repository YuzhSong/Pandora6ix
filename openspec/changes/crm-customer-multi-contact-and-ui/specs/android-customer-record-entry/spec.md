## Purpose

Defines the Android capability to create follow-up and activity records for a customer in the same format as the web, and to keep customer records synchronized with the web through the shared backend.

## ADDED Requirements

### Requirement: Create follow-up record from Android
The Android client SHALL allow an authorized employee to add a follow-up record in the customer's follow-up section, submitting the same fields as the web: occurrence date and time, method (options PHONE/WECHAT/IN_PERSON/EMAIL/OTHER), content, feedback, and outcome. Occurrence date and time MUST be selected with separate date and time wheel buttons reusing the task calendar wheel dialogs, each button on its own full-width row. Selecting method 'OTHER' SHALL reveal a required specific-method input, and the entered text MUST be submitted directly as the record's method value instead of being appended to the content. The backend SHALL accept arbitrary non-blank method text up to 64 characters. The dialog SHALL NOT offer a next-contact-time field.

#### Scenario: Follow-up submitted and visible
- **WHEN** an authorized employee submits a follow-up with valid fields from the Android customer detail
- **THEN** the follow-up is stored and appears in the follow-up list and in the customer timeline

#### Scenario: Other follow-up method requires detail
- **WHEN** method '其他' is selected and the specific follow-up method is blank
- **THEN** the submission is rejected with a visible error

#### Scenario: Follow-up uses date and time wheel buttons
- **WHEN** the employee edits the occurrence time of a follow-up
- **THEN** date and time are chosen through separate wheel buttons styled like the task entry wheels, with the date button and the time button each occupying its own row

#### Scenario: Other follow-up method stored directly
- **WHEN** method '其他' is selected and the employee enters '线上会议' as the specific follow-up method
- **THEN** the follow-up is submitted with method '线上会议' and the content is unchanged by the method text

### Requirement: Create activity record from Android
The Android client SHALL allow an authorized employee to add an activity record in the customer's activity section, submitting the same fields as the web: activity type (options VISIT/SALON/SERVICE/OTHER), title, occurrence date, note, and executor. The occurrence date controls MUST be presented as separate date and time wheel buttons reusing the task calendar wheel dialogs, each button on its own full-width row. Selecting activity type 'OTHER' SHALL reveal a required specific-activity-method input whose entered text MUST be submitted directly as the record's activity type instead of being appended to the note. The backend SHALL accept arbitrary non-blank activity type text up to 64 characters.

#### Scenario: Activity submitted and visible
- **WHEN** an authorized employee submits an activity with valid fields from the Android customer detail
- **THEN** the activity is stored and appears in the activity list and in the customer timeline

#### Scenario: Other activity type requires detail
- **WHEN** activity type '其他' is selected and the specific activity method is blank
- **THEN** the submission is rejected with a visible error

#### Scenario: Other activity type stored directly
- **WHEN** activity type '其他' is selected and the employee enters '线上会议' as the specific activity method
- **THEN** the activity is submitted with activity type '线上会议' and the note is unchanged by the type text

### Requirement: Record timestamps displayed in Beijing time with seconds
Follow-up and activity timestamps shown on the customer timeline and original-record views (发生时间, 录入时间, 下次联系) SHALL be formatted as `yyyy-MM-dd HH:mm:ss` in Asia/Shanghai rather than raw ISO instants.

#### Scenario: Raw UTC instant is formatted
- **WHEN** a record timestamp is `2026-12-18T13:38:17.482405Z`
- **THEN** the displayed value is `2026-12-18 21:38:17`

### Requirement: Original record dialog fits its content
The 查看原记录 dialog SHALL size to the loaded record content and SHALL NOT reserve a large blank area below the 返回时间轴 action.

#### Scenario: Short original record is viewed
- **WHEN** a user opens 查看原记录 for a short record
- **THEN** 返回时间轴 appears directly below the fields without extra blank space

### Requirement: Records synchronized with web
Records created from Android SHALL be persisted through the shared backend endpoints so that the same records are visible from the web client after refresh.

#### Scenario: Web sees Android record
- **WHEN** a follow-up or activity is created on Android and the web client reloads that customer's records
- **THEN** the newly created record is present in the web view
