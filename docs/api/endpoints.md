# 端点参考

[调用示例与权限说明](README.md) · [请求字段](requests.md) · [OpenAPI 模型](../../backend/openapi.json)

路径均相对 `/api/v1`。点击路径查看 Controller，花括号为路径参数。查询项后 `?` 表示可省略，`=` 给出默认值，`[]` 表示可重复。`K` 表示可传 `Idempotency-Key` 请求头。请求体链接指向具体字段。结果列是 HTTP 状态和 `data` 模型，文件及空响应除外。

[身份](#会话与组织) · [人事](#人员与凭据) · [审计](#操作日志) · [任务](#标签与任务) · [审批](#审批执行与日历) · [日报](#日报留言与重要条目) · [首页](#每日事项公司事项与导图) · [消息](#消息与设备) · [客户](#客户档案与分配) · [跟进](#跟进联系计划与时间轴) · [权益](#活动权益与奖励) · [订单](#商城与会员期) · [合同](#劳动合同) · [AI](#ai-探索馆)

## 会话与组织

| 方法与路径 | 参数与请求体 | 成功结果 | 权限 |
|---|---|---|---|
| [`POST /auth/login`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L26) | [Login](requests.md#login) | 200 LoginResult | 公开 |
| [`GET /me`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L31) | — | 200 Profile | 登录本人 |
| [`POST /me/password`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L36) | [Password](requests.md#password) | 204 | 登录本人 |
| [`POST /auth/logout`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L42) | — | 204 | 登录本人 |
| [`POST /admin/enterprise-initializations`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L48) | `K` · `X-Bootstrap-Token` · [EnterpriseCreate](requests.md#enterprisecreate) | 201 Enterprise | 初始化令牌 |
| [`GET /admin/enterprise`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L57) | — | 200 Enterprise | 管理员 |
| [`PATCH /admin/enterprise`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L62) | [EnterprisePatch](requests.md#enterprisepatch) | 200 Enterprise | 管理员 |
| [`GET /admin/org-units`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L67) | `cursor?` · `limit=20` | 200 OrgUnitPage | 管理员 |
| [`POST /admin/org-units`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L74) | [OrgCreate](requests.md#orgcreate) | 201 OrgUnit | 管理员 |
| [`PATCH /admin/org-units/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L80) | [OrgPatch](requests.md#orgpatch) | 200 OrgUnit | 管理员 |
| [`DELETE /admin/org-units/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L85) | [OrgDelete](requests.md#orgdelete) | 204 | 管理员 |

## 人员与凭据

| 方法与路径 | 参数与请求体 | 成功结果 | 权限 |
|---|---|---|---|
| [`GET /admin/credential-handoffs`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L91) | `userId?` | 200 CredentialHandoffPage | 管理员 |
| [`GET /admin/users`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L96) | `q?` · `cursor?` · `limit=20` | 200 UserPage | 管理员 |
| [`POST /admin/users`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L104) | [UserCreate](requests.md#usercreate) | 201 User | 管理员 |
| [`PATCH /admin/users/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L110) | [UserPatch](requests.md#userpatch) | 200 User | 管理员 |
| [`POST /admin/users/{id}/departure`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L115) | [UserDeparture](requests.md#userdeparture) | 200 User | 管理员 |
| [`POST /admin/users/{id}/departure-reversal`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L120) | [UserDepartureReversal](requests.md#userdeparturereversal) | 200 User | 管理员 |
| [`POST /admin/users/{id}/job-change`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L125) | [UserJobChange](requests.md#userjobchange) | 200 User | 管理员 |
| [`POST /admin/users/{id}/manager-replacement`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L130) | [ManagerReplacement](requests.md#managerreplacement) | 200 ManagerReplacementResult | 管理员 |
| [`GET /admin/users/{id}/personnel-changes`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L135) | — | 200 PersonnelChangePage | 管理员 |
| [`POST /admin/users/{id}/password-reset`](../../backend/src/main/java/com/pandora6ix/backend/controller/IdentityController.java#L140) | [UserPasswordReset](requests.md#userpasswordreset) | 200 User | 管理员 |
| [`GET /users/{id}/avatar`](../../backend/src/main/java/com/pandora6ix/backend/controller/AvatarController.java#L32) | — | 200 图片 | 同企业 |
| [`PUT /users/{id}/avatar`](../../backend/src/main/java/com/pandora6ix/backend/controller/AvatarController.java#L42) | [UserAvatar](requests.md#useravatar) | 204 | 本人或管理员 |
| [`GET /users/{id}/contact`](../../backend/src/main/java/com/pandora6ix/backend/controller/MemberContactController.java#L18) | — | 200 MemberContact | 管理范围内有效下级 |

## 操作日志

| 方法与路径 | 参数与请求体 | 成功结果 | 权限 |
|---|---|---|---|
| [`GET /admin/operation-logs`](../../backend/src/main/java/com/pandora6ix/backend/controller/OperationLogController.java#L10) | `keyword?` · `module?` · `action?` · `source?` · `result?` · `from?` · `to?` · `cursor?` · `snapshotToken?` · `limit=20` | 200 items、total、nextCursor、snapshotToken | 管理员 |
| [`GET /admin/operation-logs/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/OperationLogController.java#L11) | — | 200 OperationLogDetail | 管理员 |

## 标签与任务

| 方法与路径 | 参数与请求体 | 成功结果 | 权限 |
|---|---|---|---|
| [`GET /tags`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L30) | `name?` · `cursor?` · `limit=20` | 200 TagPage | 企业业务用户 |
| [`POST /tags`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L38) | [TagCreate](requests.md#tagcreate) | 201 Tag | 创始人或部门负责人 |
| [`PATCH /tags/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L44) | [TagPatch](requests.md#tagpatch) | 200 Tag | 创始人或部门负责人 |
| [`DELETE /tags/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L49) | — | 200 TagDeleted | 创始人或部门负责人 |
| [`GET /tasks/recipient-candidates`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L54) | `q?` · `cursor?` · `limit=20` · `scope=managed` | 200 RecipientPage | 按 scope 分权 |
| [`GET /tasks`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L63) | `from?` · `to?` · `scope=mine` · `tagIds[]?` · `cursor?` · `limit=20` | 200 TaskPage | 业务可见范围 |
| [`POST /tasks`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L79) | `K` · [TaskCreate](requests.md#taskcreate) | 201 Task | 业务 |
| [`GET /tasks/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L74) | — | 200 Task | 业务可见范围 |
| [`PATCH /tasks/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L114) | [TaskPatch](requests.md#taskpatch) | 200 Task | 创建者 |
| [`POST /tasks/recurring`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L88) | `K` · [TaskCreate](requests.md#taskcreate) | 201 Task | 业务 |
| [`GET /tasks/{id}/scope`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L97) | — | 200 TaskScope | 业务可见范围 |
| [`POST /tasks/{id}/scoped-edit`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L100) | `K` · [ScopedEdit](requests.md#scopededit) | 200 Task | 创建者 |
| [`POST /tasks/{id}/scoped-status`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L107) | `K` · [ScopedStatus](requests.md#scopedstatus) | 200 Task | 有执行权限 |

## 审批、执行与日历

| 方法与路径 | 参数与请求体 | 成功结果 | 权限 |
|---|---|---|---|
| [`GET /task-reviews`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskReviewController.java#L26) | `scope=pending` · `cursor?` · `limit=20` | 200 TaskReviewPage | 审核人或提交人 |
| [`GET /task-reviews/pending-count`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskReviewController.java#L34) | — | 200 TaskReviewPendingCount | 审核人 |
| [`GET /task-reviews/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskReviewController.java#L39) | — | 200 TaskReview | 审核人或提交人 |
| [`POST /task-reviews/{id}/decision`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskReviewController.java#L44) | `K` · [ReviewDecision](requests.md#reviewdecision) | 200 ReviewDecisionResult | 当前直属审核人 |
| [`POST /task-assignments/{id}/progress-records`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L119) | `K` · [Progress](requests.md#progress) | 201 ProgressResult | 执行人 |
| [`PATCH /task-assignments/{id}/status`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L130) | `K` · [AssignmentStatus](requests.md#assignmentstatus) | 200 AssignmentStatusResult | 执行人 |
| [`POST /tasks/{id}/complete`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L137) | `K` · [Complete](requests.md#complete) | 200 Assignment | 个人任务本人 |
| [`POST /task-assignments/{id}/completion-requests`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L147) | `K` · [CompletionRequest](requests.md#completionrequest) | 201 CompletionResult | 执行人 |
| [`POST /task-completion-requests/{id}/decision`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L162) | `K` · [Decision](requests.md#decision) | 200 CompletionResult | 指定验收人 |
| [`GET /task-completion-requests`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L173) | `scope=pending` · `cursor?` · `limit=20` | 200 CompletionQueueItemPage | 验收人或申请人 |
| [`GET /task-completion-requests/pending-count`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L181) | — | 200 TaskReviewPendingCount | 指定验收人 |
| [`GET /calendar`](../../backend/src/main/java/com/pandora6ix/backend/controller/TaskController.java#L186) | `mode` · `anchorDate` · `tagIds[]?` · `cursor?` · `limit=20` | 200 Calendar | 业务可见范围 |

## 日报、留言与重要条目

| 方法与路径 | 参数与请求体 | 成功结果 | 权限 |
|---|---|---|---|
| [`GET /work-logs`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L32) | `date?` · `from?` · `to?` · `scope=mine` · `cursor?` · `limit=20` | 200 JournalPage | 本人或管理范围 |
| [`POST /work-logs`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L77) | `K` · [JournalCreate](requests.md#journalcreate) | 201 Journal | 业务本人 |
| [`GET /work-logs/dates`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L44) | — | 200 JournalDates | 业务本人 |
| [`GET /work-logs/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L49) | — | 200 Journal | 本人或管理范围 |
| [`PATCH /work-logs/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L86) | [JournalPatch](requests.md#journalpatch) | 200 Journal | 业务本人 |
| [`DELETE /work-logs/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L91) | — | 200 JournalDeleted | 业务本人 |
| [`GET /work-logs/{id}/comments`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L55) | — | 200 JournalCommentPage | 本人或管理范围 |
| [`POST /work-logs/{id}/comments`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L60) | [JournalComment](requests.md#journalcomment) | 201 JournalCommentView | 可读的上级 |
| [`DELETE /work-log-comments/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L67) | — | 200 JournalCommentDeleted | 留言人 |
| [`GET /work-log-entries/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L72) | — | 200 WorkEntry | 本人或管理范围 |
| [`GET /me/important-entry-candidates`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L96) | `cursor?` · `limit=20` | 200 WorkEntryPage | 业务本人 |
| [`GET /me/important-entries`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L103) | — | 200 ImportantSelection | 业务本人 |
| [`PUT /me/important-entries`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L108) | [Selection](requests.md#selection) | 200 ImportantSelection | 业务本人 |

## 每日事项、公司事项与导图

| 方法与路径 | 参数与请求体 | 成功结果 | 权限 |
|---|---|---|---|
| [`GET /personal-daily-items`](../../backend/src/main/java/com/pandora6ix/backend/controller/PersonalDailyItemController.java#L23) | `cursor?` · `limit=100` | 200 PersonalDailyItemPage | 登录本人 |
| [`POST /personal-daily-items`](../../backend/src/main/java/com/pandora6ix/backend/controller/PersonalDailyItemController.java#L33) | [PersonalDailyItemInput](requests.md#personaldailyiteminput) | 201 PersonalDailyItem | 登录本人 |
| [`GET /personal-daily-items/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/PersonalDailyItemController.java#L28) | — | 200 PersonalDailyItem | 登录本人 |
| [`PUT /personal-daily-items/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/PersonalDailyItemController.java#L39) | [PersonalDailyItemInput](requests.md#personaldailyiteminput) | 200 PersonalDailyItem | 登录本人 |
| [`DELETE /personal-daily-items/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/PersonalDailyItemController.java#L44) | — | 200 PersonalDailyItemDeleted | 登录本人 |
| [`GET /company-important-items`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L113) | `cursor?` · `limit=20` | 200 CompanyItemPage | 同企业 |
| [`POST /company-important-items`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L125) | `K` · [ItemCreate](requests.md#itemcreate) | 201 CompanyItem | 管理员或创始人 |
| [`GET /company-important-items/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L120) | — | 200 CompanyItem | 同企业 |
| [`PATCH /company-important-items/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L135) | [ItemPatch](requests.md#itempatch) | 200 CompanyItem | 管理员或创始人 |
| [`GET /dashboard`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L140) | — | 200 Dashboard | 业务本人 |
| [`GET /dashboard/task-items`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L145) | `cursor?` · `limit=20` | 200 TaskPage | 业务本人 |
| [`GET /statistics`](../../backend/src/main/java/com/pandora6ix/backend/controller/JournalController.java#L152) | — | 200 Statistics | 业务本人 |

## 消息与设备

| 方法与路径 | 参数与请求体 | 成功结果 | 权限 |
|---|---|---|---|
| [`GET /notifications`](../../backend/src/main/java/com/pandora6ix/backend/controller/NotificationController.java#L20) | `cursor?` · `limit=20` | 200 NotificationPage | 登录本人 |
| [`GET /notifications/unread-count`](../../backend/src/main/java/com/pandora6ix/backend/controller/NotificationController.java#L27) | — | 200 UnreadCount | 登录本人 |
| [`POST /notifications/{id}/read`](../../backend/src/main/java/com/pandora6ix/backend/controller/NotificationController.java#L33) | — | 200 Notification | 登录本人 |
| [`POST /push-devices`](../../backend/src/main/java/com/pandora6ix/backend/controller/PushDeviceController.java#L20) | [PushDeviceRegistration](requests.md#pushdeviceregistration) | 200 PushDeviceRegistrationResult | 登录本人 |
| [`DELETE /push-devices/{installationId}`](../../backend/src/main/java/com/pandora6ix/backend/controller/PushDeviceController.java#L25) | — | 200 PushDeviceRegistrationResult | 登录本人 |

## 客户档案与分配

| 方法与路径 | 参数与请求体 | 成功结果 | 权限 |
|---|---|---|---|
| [`POST /admin/crm/customer-imports`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmCustomerController.java#L27) | [CustomerImport](requests.md#customerimport) | 201 CustomerImportResult | 创始人 |
| [`POST /admin/crm/customer-imports/check`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmCustomerController.java#L33) | [CustomerImport](requests.md#customerimport) | 200 CustomerDuplicateCheck | 管理员或创始人 |
| [`GET /crm/customers`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmCustomerController.java#L36) | `cursor?` · `limit=20` · `keyword?` · `departmentId?` · `orgUnitId?` · `customerType?`（仅兼容 `PERSONAL`） · `source?` · `membershipTier?` · `membershipExpiry?` · `assignment?` · `ownership?` | 200 CrmCustomerPage | 客户可见范围 |
| [`POST /crm/customers`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmCustomerController.java#L55) | [CrmCustomerCreate](requests.md#crmcustomercreate) | 201 CrmCustomerDetail | 创始人 |
| [`GET /crm/customer-capabilities`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmCustomerController.java#L47) | — | 200 CustomerCapabilities | 客户可见范围 |
| [`GET /crm/customers/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmCustomerController.java#L50) | — | 200 CrmCustomerDetail | 客户可见范围 |
| [`PATCH /crm/customers/{id}`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmCustomerController.java#L61) | [CrmCustomerEdit](requests.md#crmcustomeredit) | 200 CrmCustomerDetail | 管理员或创始人 |
| [`PATCH /crm/customers/{id}/department`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmCustomerController.java#L66) | [CrmCustomerDepartment](requests.md#crmcustomerdepartment) | 200 CrmCustomerDetail | 管理员或创始人 |
| [`PATCH /crm/customers/{id}/owner`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmCustomerController.java#L71) | [CrmCustomerOwner](requests.md#crmcustomerowner) | 200 CrmCustomerDetail | 创始人 |
| [`GET /crm/customers/{id}/contacts`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmCustomerController.java#L76) | — | 200 CrmCustomerContacts | 客户可见范围 |
| [`PATCH /crm/customers/{id}/contacts`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmCustomerController.java#L81) | [CrmCustomerContactsCommand](requests.md#crmcustomercontactscommand) | 200 CrmCustomerDetail | 创始人 |

## 跟进、联系计划与时间轴

| 方法与路径 | 参数与请求体 | 成功结果 | 权限 |
|---|---|---|---|
| [`GET /crm/customers/{id}/service-context`](../../backend/src/main/java/com/pandora6ix/backend/controller/CustomerServiceController.java#L16) | — | 200 CustomerServiceContext | 客户可见范围 |
| [`GET /crm/customers/{id}/followups`](../../backend/src/main/java/com/pandora6ix/backend/controller/CustomerServiceController.java#L18) | `cursor?` · `limit=20` · `keyword?` | 200 CustomerServicePage | 跟进可读 |
| [`POST /crm/customers/{id}/followups`](../../backend/src/main/java/com/pandora6ix/backend/controller/CustomerServiceController.java#L20) | [CrmFollowupCreate](requests.md#crmfollowupcreate) | 201 CustomerServiceRecord | 本人执行并获授权 |
| [`GET /crm/customers/{id}/contact-plans`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmManagementController.java#L18) | `cursor?` · `limit=20` | 200 CrmContactPlanPage | 跟进可读，普通用户限本人计划 |
| [`POST /crm/customers/{id}/contact-plans`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmManagementController.java#L22) | [CrmContactPlanCreate](requests.md#crmcontactplancreate) | 201 CrmContactPlan | 客户管理权 |
| [`GET /crm/my-contact-plans`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmManagementController.java#L20) | `cursor?` · `limit=20` | 200 CrmContactPlanPage | 业务执行人 |
| [`PATCH /crm/customers/{id}/contact-plans/{planId}`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmManagementController.java#L24) | [CrmContactPlanEdit](requests.md#crmcontactplanedit) | 200 CrmContactPlan | 客户管理权 |
| [`POST /crm/customers/{id}/contact-plans/{planId}/cancel`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmManagementController.java#L26) | [CrmContactPlanCancel](requests.md#crmcontactplancancel) | 200 CrmContactPlan | 客户管理权 |
| [`GET /crm/customers/{id}/timeline`](../../backend/src/main/java/com/pandora6ix/backend/controller/CustomerServiceController.java#L28) | `type?` · `cursor?` · `limit=20` | 200 CustomerTimelinePage | 客户范围及记录授权，订单要求下单时间可见 |
| [`GET /crm/customers/{id}/service-records/{type}/{recordId}`](../../backend/src/main/java/com/pandora6ix/backend/controller/CustomerServiceController.java#L30) | — | 200 CustomerServiceRecord | 客户范围及记录或订单字段授权 |
| [`GET /admin/crm/customer-timeline`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmManagementController.java#L14) | `month` · `type?` · `keyword?` · `executorUserId?` · `cursor?` · `limit=20` | 200 CrmCustomerTimelineBoard | 客户管理权 |
| [`GET /admin/crm/records`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmManagementController.java#L16) | `type?` · `customerId?` · `executorUserId?` · `keyword?` · `from?` · `to?` · `status?` · `cursor?` · `limit=20` | 200 CrmManagementRecordPage | 客户管理权 |

## 活动、权益与奖励

| 方法与路径 | 参数与请求体 | 成功结果 | 权限 |
|---|---|---|---|
| [`GET /crm/customers/{id}/activities`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmCustomerController.java#L86) | `cursor?` · `limit=20` | 200 CrmActivityPage | 完整客户管理权，历史查询 |
| [`POST /crm/customers/{id}/activities`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmCustomerController.java#L92) | [CrmActivityCreate](requests.md#crmactivitycreate) | 403 | 活动授权已停用，不再接受员工登记 |
| [`GET /crm/customers/{id}/entitlements`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmCustomerController.java#L98) | `cursor?` · `limit=20` | 200 CrmEntitlementPage | 权益可读 |
| [`POST /crm/customers/{id}/entitlements`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmCustomerController.java#L104) | [CrmEntitlementCreate](requests.md#crmentitlementcreate) | 201 CrmEntitlement | 客户管理权 |
| [`PATCH /crm/customers/{id}/entitlements/{entitlementId}/status`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmCustomerController.java#L110) | [CrmEntitlementStatus](requests.md#crmentitlementstatus) | 200 CrmEntitlement | 本人执行并获授权 |
| [`PATCH /crm/customers/{id}/entitlements/{entitlementId}/enabled`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmManagementController.java#L28) | [CrmEntitlementEnabled](requests.md#crmentitlementenabled) | 200 CrmEntitlementAvailability | 客户管理权 |
| [`GET /crm/customers/{id}/entitlements/{entitlementId}/uses`](../../backend/src/main/java/com/pandora6ix/backend/controller/CustomerServiceController.java#L23) | `cursor?` · `limit=20` | 200 CustomerServicePage | 权益可读 |
| [`POST /crm/customers/{id}/entitlements/{entitlementId}/uses`](../../backend/src/main/java/com/pandora6ix/backend/controller/CustomerServiceController.java#L25) | [CrmServiceUseCreate](requests.md#crmserviceusecreate) | 201 CustomerServiceRecord | 本人执行并获授权 |
| [`GET /admin/crm/internal-events`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmRelationshipController.java#L25) | `keyword?` · `from?` · `to?` · `cursor?` · `limit=20` | 200 CrmInternalEventPage | 客户管理权 |
| [`POST /admin/crm/internal-events`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmRelationshipController.java#L34) | [CrmInternalEventCreate](requests.md#crminternaleventcreate) | 201 CrmRelationshipCreated | 创始人 |
| [`GET /admin/crm/member-awards`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmRelationshipController.java#L40) | `keyword?` · `month?` · `kind?` · `customerId?` · `cursor?` · `limit=20` | 200 CrmMemberAwardPage | 客户管理权 |
| [`POST /admin/crm/member-awards`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmRelationshipController.java#L50) | [CrmMemberAwardCreate](requests.md#crmmemberawardcreate) | 201 CrmRelationshipCreated | 创始人 |

## 商城与会员期

| 方法与路径 | 参数与请求体 | 成功结果 | 权限 |
|---|---|---|---|
| [`POST /admin/crm/mall-orders/preview`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmMallOrderController.java#L22) | [CrmMallOrderBatch](requests.md#crmmallorderbatch) | 200 CrmMallOrderReceipt | 客户管理权 |
| [`POST /admin/crm/mall-orders/import`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmMallOrderController.java#L27) | [CrmMallOrderBatch](requests.md#crmmallorderbatch) | 200 CrmMallOrderReceipt | 客户管理权 |
| [`GET /admin/crm/mall-orders`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmMallOrderController.java#L32) | `customerId?` · `keyword?` · `cursor?` · `limit=10` | 200 CrmMallOrderPage | 客户管理权 |
| [`GET /admin/crm/customers/{id}/mall-membership`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmMallOrderController.java#L38) | — | 200 CrmMallMembership | 客户管理权 |
| [`POST /admin/crm/customers/{id}/mall-membership`](../../backend/src/main/java/com/pandora6ix/backend/controller/CrmMallOrderController.java#L43) | [CrmMallPeriodCreate](requests.md#crmmallperiodcreate) | 200 CrmMallMembership | 客户管理权 |

## 劳动合同

| 方法与路径 | 参数与请求体 | 成功结果 | 权限 |
|---|---|---|---|
| [`GET /crm/contracts`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmContractController.java#L32) | `q?` · `expiry?` · `offset=0` · `departmentId?` · `orgUnitId?` · `employeeUserId?` · `hasAttachment?` | 200 EmploymentContractList | 管理员或合同本人 |
| [`POST /crm/contracts`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmContractController.java#L51) | [EmploymentContract](requests.md#employmentcontract) | 拒绝 422 | 管理员 |
| [`GET /crm/contracts/{id}`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmContractController.java#L40) | — | 200 EmploymentContractView | 管理员或合同本人 |
| [`PUT /crm/contracts/{id}`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmContractController.java#L73) | [EmploymentContract](requests.md#employmentcontract) | 200 EmploymentContractView | 管理员 |
| [`POST /crm/contracts/extract-word`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmContractController.java#L45) | 表单 `file` | 200 WordContractText | 管理员 |
| [`POST /crm/contracts/with-attachment`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmContractController.java#L58) | 表单 contract、file | 拒绝 422 | 管理员 |
| [`POST /admin/users/with-contract`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmContractController.java#L66) | 表单 [user](requests.md#usercreate)、[contract](requests.md#employmentcontract)、`file` | 201 User | 管理员 |
| [`PUT /crm/contracts/{id}/attachment`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmContractController.java#L78) | 表单 `version`、`file` | 200 EmploymentContractView | 管理员 |
| [`GET /crm/contracts/{id}/attachment`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmContractController.java#L83) | — | 200 附件 | 管理员或合同本人 |
| [`GET /employment-contracts/people`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmContractController.java#L88) | — | 200 EmploymentContractPeople | 移动合同范围 |
| [`GET /employment-contracts/people/{id}`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmContractController.java#L93) | — | 200 MobileEmploymentContractList | 移动合同范围 |
| [`GET /employment-contracts/{id}/attachment`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmContractController.java#L98) | — | 200 附件 | 移动合同范围 |
| [`GET /employment-contracts/{id}/word-preview`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmContractController.java#L103) | — | 200 WordContractPreview | 移动合同范围 |

## AI 探索馆

| 方法与路径 | 参数与请求体 | 成功结果 | 权限 |
|---|---|---|---|
| [`GET /ai/fortune`](../../backend/src/main/java/com/pandora6ix/backend/controller/AiController.java#L24) | `zodiac?` | 200 AiFortune | 业务 |
| [`GET /ai/personality/questions`](../../backend/src/main/java/com/pandora6ix/backend/controller/AiController.java#L29) | — | 200 AiPersonalityQuestions | 业务 |
| [`POST /ai/personality`](../../backend/src/main/java/com/pandora6ix/backend/controller/AiController.java#L34) | [PersonalityAnswers](requests.md#personalityanswers) | 200 AiPersonality | 业务 |
| [`POST /ai/tarot`](../../backend/src/main/java/com/pandora6ix/backend/controller/AiController.java#L39) | [TarotDraw](requests.md#tarotdraw) | 200 AiTarot | 业务 |
| [`POST /ai/career-map`](../../backend/src/main/java/com/pandora6ix/backend/controller/AiController.java#L45) | — | 200 AiCareerMap | 业务 |
| [`POST /ai/company-outlook`](../../backend/src/main/java/com/pandora6ix/backend/controller/AiController.java#L51) | — | 200 AiCompanyOutlook | 业务 |

## 历史 dev2 专用路由

仅 `dev2` 启用以下三个专用 Controller，替换默认 CRM 客户与服务模块。请求类型在 [crm 包](../../backend/src/main/java/com/pandora6ix/backend/crm/) 定义，列表用 offset。合同控制器仍共用。示例为 `GET /api/v1/crm/businesses?mine=true&offset=0`。

| 方法与路径 | 参数与请求体 | 成功结果 | 权限 |
|---|---|---|---|
| [`GET /crm/benefits/{id}/uses`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmMembershipController.java#L65) | `offset=0` | 200 列表 | 登录，按归属过滤 |
| [`POST /crm/benefits/{id}/uses`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmMembershipController.java#L70) | `CrmMemberships.UseInput` | 201 对象 | 管理员或创始人 |
| [`PUT /crm/benefits/{id}/uses/{use}`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmMembershipController.java#L76) | `CrmMemberships.UseInput` | 200 对象 | 管理员或创始人 |
| [`GET /crm/businesses`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmBusinessController.java#L26) | `mine=false` · `q?` · `kind?` · `status?` · `customerId?` · `offset=0` | 200 列表 | 登录，按归属过滤 |
| [`POST /crm/businesses`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmBusinessController.java#L39) | `CrmBusiness.Input` | 201 对象 | 管理员或创始人 |
| [`GET /crm/businesses/{id}`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmBusinessController.java#L34) | — | 200 对象 | 登录，按归属过滤 |
| [`PUT /crm/businesses/{id}`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmBusinessController.java#L45) | `CrmBusiness.Input` | 200 对象 | 管理员或创始人 |
| [`GET /crm/capabilities`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmCustomerController.java#L27) | — | 200 对象 | 登录 |
| [`GET /crm/customers`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmCustomerController.java#L38) | `mine=false` · `q?` · `kind?` · `offset=0` | 200 列表 | 登录，按归属过滤 |
| [`POST /crm/customers`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmCustomerController.java#L50) | `CrmCustomers.Input` | 201 对象 | 管理员或创始人 |
| [`GET /crm/customers/{id}`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmCustomerController.java#L45) | — | 200 对象 | 登录，按归属过滤 |
| [`PUT /crm/customers/{id}`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmCustomerController.java#L56) | `CrmCustomers.Input` | 200 对象 | 管理员或创始人 |
| [`GET /crm/memberships`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmMembershipController.java#L26) | `q?` · `customerId?` · `offset=0` | 200 列表 | 登录，按归属过滤 |
| [`POST /crm/memberships`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmMembershipController.java#L37) | `CrmMemberships.MembershipInput` | 201 对象 | 管理员或创始人 |
| [`GET /crm/memberships/{id}`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmMembershipController.java#L32) | — | 200 对象 | 登录，按归属过滤 |
| [`PUT /crm/memberships/{id}`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmMembershipController.java#L43) | `CrmMemberships.MembershipInput` | 200 对象 | 管理员或创始人 |
| [`GET /crm/memberships/{id}/benefits`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmMembershipController.java#L48) | `offset=0` | 200 列表 | 登录，按归属过滤 |
| [`POST /crm/memberships/{id}/benefits`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmMembershipController.java#L53) | `CrmMemberships.BenefitInput` | 201 对象 | 管理员或创始人 |
| [`PUT /crm/memberships/{id}/benefits/{benefit}`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmMembershipController.java#L59) | `CrmMemberships.BenefitInput` | 200 对象 | 管理员或创始人 |
| [`GET /crm/people`](../../backend/src/main/java/com/pandora6ix/backend/crm/CrmCustomerController.java#L33) | — | 200 列表 | 管理员或创始人 |
