# 核心业务与已有测试清单（初稿）

> **中期工作稿 · `6b8b482`** · 保留当时的待办、用例及判断。现行测试入口见[系统测试报告](../testing/README.md)。

此清单是风险梳理而非用例完整性声明。对应路径位于 `backend/src/main/java/com/pandora6ix/backend/`；既有测试名称属于 `backend/src/test/java/com/pandora6ix/backend/BusinessApiIntegrationTests.java`，除非特别说明。各方法的三类用例和实际运行结果仍需单独追踪。

| 领域 | 重点方法和接口/页面 | 需求依据 | 已有测试线索及缺口 |
| --- | --- | --- | --- |
| 认证、会话、权限 | `IdentityService.login/current/logout/password`；`IdentityController` 的 `/auth/login`、`/me`、`/auth/logout`；Web 登录 | `openspec/specs/backend-identity-directory/spec.md` | `accountIdentifierSelectsTenantAndLegacyLoginRemainsSupported`、`bootstrapAuthenticationAndUnknownCredentialsAreClosed`、`logoutAndExpiredSessionsCannotReadBusinessData`；方法级分支待核对 |
| 员工维护 | `DirectoryService.createUser/patchUser/users`，`PersonnelLifecycleService.depart/reverseDeparture`；`/admin/users`；Web 人员创建、编辑、批量 | 同主规范、`openspec/changes/fix-web-personnel-validation`、`openspec/changes/archive/2026-10-27-personnel-lifecycle` | `concurrentPersonnelCreatesRejectDuplicateIdentityNumbers`、`personnelEditsRejectAnotherIdentityNumberAndPreserveHistoricalDuplicates`、`concurrentPhoneClaimsIgnoreFormattingAndPreventDuplicateEdits`、`legacyProfileNullsAndInvalidPersonnelWritesAreAtomic`；需核实跨企业、离职及 Web 交互 |
| 组织和上下级 | `DirectoryService.createOrg/patchOrg/deleteOrg`，`PersonnelLifecycleService.changeJob/replaceManager`；`/admin/org-units`，Web 组织管理 | `openspec/specs/backend-identity-directory/spec.md`、人员生命周期变更 | `hierarchyCyclesAndStaleVersionsAreAtomic`、`managerReplacementTransfersPeopleAtomicallyAndPreservesCredentials`、`deleteOrganizationRequiresAdminAndHidesForeignEnterpriseUnits`；需梳理具体方法分支 |
| 任务创建、编辑、查询 | `TaskService.create/patch/list/calendar`；`/tasks`、`/calendar`；Android 任务与日历 | `openspec/specs/backend-task-workflow/spec.md` 及相关变更 | `tasksArePendingAndUnapprovedAssignmentsCannotExecute`、`timedTasksMayCrossDaysWhileIncreasingEndpointsAreRequired`、`calendarUsesCompleteMonthRangeHasNoLogsAndCanPageHistoricalTasks`；待映射方法级边界 |
| 审批、执行、验收 | `TaskReviewService.decide`；`TaskService.progress/setWorkStatus/complete/requestCompletion/decide`；`/task-reviews` 和完成相关接口 | `openspec/specs/backend-task-workflow/spec.md`、`openspec/changes/task-completion-approval` | `realDelegatedApprovalAndAcceptanceCompleteAllRecipients`、`reviewDecisionsAreIdempotentAndRejectChangedCommands`、`concurrentReviewDecisionsPersistExactlyOneTransition`、`rejectedAcceptanceReactivatesAssignmentWithoutRewritingHistory`；待逐项映射 |
| 重复日期 | `RecurrenceDates.generate`、`TaskService.create` 的重复路径；`/tasks/recurring`；Android 任务录入 | `openspec/changes/recurring-task-schedules/specs/recurring-task-schedules/spec.md` | `RecurrenceDatesTests` 方法级，接口有 `recurringTasksAreIndependentAndRetriesAreIdempotent`、`recurringFailureInSecondOccurrenceRollsBackWholeBatch`；首批补充见 `cases-recurrence.md` |
| 日志 | `JournalService.create/patch/detail/list`；`/work-logs`；Android 日报 | `openspec/changes/journal-edit-window`、`openspec/changes/journal-created-day-editing` 和主规范 | `journalsAreDailyUniqueStableAndOnlyAuthorEditable`、`invalidJournalPatchRollsBackAllEntriesAndVersion`、`journalEditWindowIgnoresCompanyTimezoneChanges`；待厘清两个编辑期限变更的实际适用关系 |
| 标签和通知 | `TagService` 目录操作、`NotificationService.emit/list/read`；`/tags`、通知接口；Android 通知 | 主规范及 `openspec/changes/add-notification-backend` | `tagsHonorRoleTenantPrimaryAndAndFiltering`，通知测试需进一步盘点；外部推送使用测试替身 |

精确接口路由及文档不一致之处以 controller、OpenAPI 和当前规范交叉核验；未核验前不得将此表当作覆盖完整的验收结论。
