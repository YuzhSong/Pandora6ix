# JSON 请求字段

[端点参考](endpoints.md) · [业务规则与示例](README.md)

按 Java record 名称检索。`!` 表示 Bean Validation 要求非空或使用基本类型。其余字段可能有组合约束，例如登录名与企业域、定时任务起止时刻。`LocalDate` 使用 ISO 日期，`OffsetDateTime` 需带时区偏移。类型中的对象可在本页按名称查找。长度、范围及枚举以各标题下的源码为准。

## AssignmentStatus

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L309) · `expectedVersion! Long`、`workStatus! String`、`note String`

## Complete

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L314) · `expectedAssignmentVersion! Long`

## CompletionRequest

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L321) · `expectedVersion! Long`、`note String`

## CrmActivityCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L109) · `activityType! String`、`title! String`、`occurredOn! LocalDate`、`note String`、`executorUserId String`

## CrmContactEntry

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L68) · `userId! String`、`visibleFields List<String>`、`serviceInstruction! String`、`ownerExpiresAt! OffsetDateTime`

## CrmContactPlanCancel

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L146) · `expectedVersion! Long`

## CrmContactPlanCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L141) · `requestId String`、`dueAt! OffsetDateTime`、`instruction! String`、`executorUserId! String`

## CrmContactPlanEdit

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L143) · `expectedVersion! Long`、`dueAt! OffsetDateTime`、`instruction! String`、`executorUserId! String`

## CrmCustomerContactsCommand

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L72) · `expectedVersion! Long`、`contacts! List<CrmContactEntry>`

## CrmCustomerCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L50) · `name! String`、`customerType String`（兼容值 `PERSONAL`）、`source! String`、`sourceCustomerId! String`、`details CrmProfileDetails`、`departmentId String`、`ownerUserId String`

## CrmCustomerDepartment

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L57) · `expectedVersion! Long`、`departmentId String`

## CrmCustomerEdit

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L84) · `expectedVersion! Long`、`name! String`、`customerType String`（兼容值 `PERSONAL`）、`details CrmProfileDetails`

## CrmCustomerOwner

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L59) · `expectedVersion! Long`、`ownerUserId String`、`visibleFields List<String>`、`serviceInstruction String`、`ownerExpiresAt OffsetDateTime`

## CrmEntitlementCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L132) · `kind! String`、`title! String`、`note String`

## CrmEntitlementEnabled

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L147) · `expectedVersion! Long`、`enabled! Boolean`

## CrmEntitlementStatus

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L137) · `expectedVersion! Long`、`status! String`

## CrmFollowupCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L117) · `requestId! String`、`occurredAt! OffsetDateTime`、`method! String`、`content! String`、`feedback String`、`outcome String`、`nextContactAt OffsetDateTime`、`activityId String`、`executorUserId String`、`contactPlanId String`

## CrmInternalEventCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L16) · `title! String`、`eventDate! LocalDate`、`location! String`、`note String`、`customerIds! List<String>`

## CrmMallOrderBatch

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L36) · `rows! List<CrmMallOrderRow>`

## CrmMallOrderRow

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L37) · `rowNumber! int`、`values! Map<String,String>`、`savings String`

## CrmMallPeriodCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L38) · `startsOn! LocalDate`

## CrmMemberAwardCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L22) · `customerId! String`、`month! String`、`kind! String`、`title! String`、`valueAmount! BigDecimal`、`note String`

## CrmProfileDetails

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L89) · `contactName String`、`phone String`、`email String`、`membershipNumber String`、`membershipTier String`、`membershipStatus String`、`membershipExpiresOn String`、`mallRecords List<Map<String,String>>`、`isMember Boolean`、`sourceDetail String`

## CrmServiceUseCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L126) · `requestId! String`、`occurredAt! OffsetDateTime`、`result! String`、`note String`、`executorUserId String`

## CustomerImport

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L40) · `rows! List<CustomerImportRow>`

## CustomerImportRow

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L42) · `rowNumber! Integer`、`name! String`、`customerType String`（兼容值 `PERSONAL`）、`source! String`、`sourceCustomerId! String`、`details CrmProfileDetails`、`ownerUserId String`

## CustomerTaskAssignment

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L247) · `customerId! String`、`expectedCustomerVersion! Long`、`ownerUserId! String`、`visibleFields List<String>`、`serviceInstruction String`

## Decision

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L324) · `expectedVersion! Long`、`decision! String`、`comment String`

## EmploymentContract

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L75) · `employeeUserId String`、`title! String`、`startDate! LocalDate`、`endDate! LocalDate`、`notes String`、`version Long`、`signerName String`、`jobTitle String`、`duties String`、`workLocation String`、`compensation String`、`monthlySalary BigDecimal`、`clearMonthlySalary Boolean`

## EnterpriseCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L163) · `loginDomain! String`、`name! String`、`businessTimezone String`、`adminLoginName! String`、`adminPassword! String`、`adminDisplayName! String`

## EnterprisePatch

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L172) · `expectedVersion! Long`、`name String`、`businessTimezone String`

## EntryCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L329) · `clientEntryKey! String`、`content! String`

## EntryUpsert

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L339) · `entryId String`、`clientEntryKey String`、`content! String`

## ItemCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L351) · `title! String`、`content! String`、`displayOrder! Integer`

## ItemPatch

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L356) · `expectedVersion! Long`、`title! String`、`content! String`、`displayOrder! Integer`

## JournalComment

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L371) · `content! String`

## JournalCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L333) · `workDate! LocalDate`、`entries! List<EntryCreate>`、`tagIds List<String>`、`primaryTagId String`

## JournalPatch

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L344) · `expectedVersion! Long`、`upsertEntries List<EntryUpsert>`、`deleteEntryIds List<String>`、`tagIds List<String>`、`primaryTagId String`

## Login

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L149) · `accountIdentifier String`、`enterpriseDomain String`、`loginName String`、`password! String`

## ManagerReplacement

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L195) · `expectedVersion! Long`、`successorUserId! String`、`successorExpectedVersion! Long`、`successorJobTitle! String`、`formerJobTitle! String`、`formerOrgUnitId String`

## OrgCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L177) · `name! String`、`kind! String`、`parentId String`

## OrgDelete

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L186) · `expectedVersion! Long`

## OrgPatch

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L180) · `expectedVersion! Long`、`name! String`、`kind! String`、`parentId String`

## Password

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L159) · `currentPassword! String`、`newPassword! String`

## PersonalDailyItemInput

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L31) · `id! String`、`date! LocalDate`、`content! String`、`done! Boolean`、`endDate LocalDate`、`startMinute Integer`、`endMinute Integer`

## PersonalityAnswers

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L367) · `optionIds! List<String>`

## Progress

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L294) · `expectedVersion! Long`、`progressPercent Integer`、`note String`

## PushDeviceRegistration

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L155) · `installationId! String`、`registrationId! String`

## Recurrence

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L244) · `frequency! String`、`interval! Integer`、`weekdays List<Integer>`

## ReviewDecision

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L316) · `expectedVersion! Long`、`decision! String`、`comment String`

## ScopeVersion

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L299) · `taskId! String`、`taskVersion! Long`、`assignmentId String`、`assignmentVersion Long`

## ScopedEdit

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L301) · `scope! String`、`task! TaskPatch`、`versions! List<ScopeVersion>`

## ScopedStatus

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L304) · `scope! String`、`workStatus! String`、`note String`、`versions! List<ScopeVersion>`

## Selection

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L362) · `expectedVersion! Long`、`entryIds! List<String>`

## TagCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L235) · `name! String`、`colorHex! String`

## TagPatch

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L239) · `expectedVersion! Long`、`name String`、`colorHex String`

## TarotDraw

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L374) · `question String`

## TaskCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L251) · `kind! TaskKind`、`title! String`、`description String`、`priorityLevel! Integer`、`timeKind! TimeKind`、`startDate! LocalDate`、`endDate! LocalDate`、`startTime String`、`endTime String`、`recipientIds List<String>`、`tagIds List<String>`、`primaryTagId String`、`recurrence Recurrence`、`companyWide Boolean`、`customerAssignment CustomerTaskAssignment`

## TaskPatch

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L279) · `expectedVersion! Long`、`title! String`、`description String`、`priorityLevel! Integer`、`timeKind! TimeKind`、`startDate! LocalDate`、`endDate! LocalDate`、`startTime String`、`endTime String`、`tagIds List<String>`、`primaryTagId String`、`recipientIds List<String>`、`kind TaskKind`、`companyWide Boolean`

## UserAvatar

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L233) · `dataUrl! String`

## UserCreate

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L204) · `loginName! String`、`password! String`、`displayName! String`、`orgUnitId String`、`supervisorUserId String`、`jobTitle String`、`roles! List<String>`、`gender! String`、`idNumber! String`、`phoneNumber! String`

## UserDeparture

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L192) · `expectedVersion! Long`、`departureDate! LocalDate`

## UserDepartureReversal

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L193) · `expectedVersion! Long`、`orgUnitId String`

## UserJobChange

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L199) · `expectedVersion! Long`、`jobTitle String`、`orgUnitId String`、`supervisorUserId String`、`roles! List<String>`

## UserPasswordReset

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L188) · `expectedVersion! Long`、`newPassword! String`

## UserPatch

[定义](../../backend/src/main/java/com/pandora6ix/backend/api/Contracts.java#L216) · `expectedVersion! Long`、`displayName! String`、`orgUnitId String`、`supervisorUserId String`、`jobTitle String`、`status! String`、`roles! List<String>`、`gender String`、`idNumber String`、`phoneNumber String`、`loginName String`
