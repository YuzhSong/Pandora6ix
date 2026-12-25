# 业务 API

[按模块查端点](endpoints.md) · [请求字段和类型](requests.md) · [认证与数据流](../architecture/README.md) · [业务流程](../requirements/README.md)

默认配置有 140 个业务操作，统一前缀 `/api/v1`。另有裸响应 `GET /health` 和框架端点 `GET /actuator/health`。历史 `dev2` 专用的 20 个操作列在[端点参考末尾](endpoints.md#历史-dev2-专用路由)，请勿与默认客户接口混用。

## 初始化与登录

仅对自己管理的空库执行。以下示例使用 PowerShell 7，先在 `backend/` 输入本机授权码并生成临时交付密钥。需要跨重启读取未交付凭据时，从本机秘密存储加载同一交付密钥。新密钥无法解密旧记录。

```powershell
$env:PANDORA_BOOTSTRAP_TOKEN = Read-Host '输入本机密码管理器生成的随机授权码' -MaskInput
$key = [byte[]]::new(32)
[Security.Cryptography.RandomNumberGenerator]::Fill($key)
$env:PANDORA_HANDOFF_KEY = [Convert]::ToBase64String($key)
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.address=127.0.0.1"
```

在第二个终端从密码管理器取出相同的初始化授权码并发送以下请求。管理员密码至少 10 个字符，至多 72 个 UTF-8 字节。

```powershell
$base = 'http://127.0.0.1:8080/api/v1'
$json = 'application/json; charset=utf-8'
$boot = Read-Host '本机初始化授权码' -MaskInput
$password = Read-Host '设置本机管理员密码' -MaskInput
$body = @{
  loginDomain='sample'
  name='星河示例企业'
  businessTimezone='Asia/Shanghai'
  adminLoginName='admin'
  adminDisplayName='示例管理员'
  adminPassword=$password
} | ConvertTo-Json
$headers = @{'X-Bootstrap-Token'=$boot; 'Idempotency-Key'=[guid]::NewGuid().ToString()}
$company = Invoke-RestMethod "$base/admin/enterprise-initializations" -Method Post -Headers $headers -ContentType $json -Body $body
$login = @{accountIdentifier='admin@sample'; password=$password} | ConvertTo-Json
$session = Invoke-RestMethod "$base/auth/login" -Method Post -ContentType $json -Body $login
$auth = @{Authorization="Bearer $($session.data.accessToken)"}
(Invoke-RestMethod "$base/me" -Headers $auth).data.roles
```

已建库时只需设置 `$base`、`$json`、`$password` 并从 `$login` 开始。首次初始化创建企业、公司节点和管理员。普通管理员会话不能代替初始化授权码。完成后移除初始化变量并重启，退出会话用 `POST /auth/logout`。兼容登录格式为 `enterpriseDomain`、`loginName` 加 `password`，不能与 `accountIdentifier` 混传。

## 如何读写

- 除登录、受控初始化外，发送 `Authorization: Bearer <accessToken>`。登录返回 `data.accessToken`、`tokenType`、`expiresAt`、`user`。服务端会话有效期 12 小时，角色和账号状态按请求检查。Web 还会校验 `ADMIN`。
- 普通 JSON 成功响应有 `data` 和 `requestId`。例如 `GET /notifications/unread-count` 可返回 `{"data":{"unreadCount":0},"requestId":"example"}`。204 没有正文。头像、附件按响应类型读取字节。Word 预览返回 JSON 内的 `html`。
- 日期用 `YYYY-MM-DD`，任务时刻用 `HH:mm`，带偏移的时间可用 `2026-12-01T09:00:00+08:00`。分页请求保留原过滤条件，将 `data.nextCursor` 原样编码回传至 `cursor`，直到为空。客户列表即使请求 20 条也最多返回 10 条，另有 `totalCount`、`totalPages`。合同列表使用 `offset`，操作日志翻页同时保留 `snapshotToken`。
- 读取当前对象版本再提交。任务、执行关系、完成申请分别有版本。`Idempotency-Key` 仅在端点表标 K 的操作可用，同一命令重试复用原键。服务记录正文里的 `requestId` 是客户端生成的去重键，与响应追踪号分开保存。
- [业务异常处理](../../backend/src/main/java/com/pandora6ix/backend/api/error/GlobalExceptionHandler.java)返回 `error.code`、`error.message` 及可用的 `fieldErrors`。兼容平铺 `code/message/status/path`。框架错误可能只有平铺字段，二进制接口也可能没有错误正文。

| HTTP | 客户端处理 |
|---|---|
| 400 | 检查 JSON、未知字段、参数格式或缺少的请求部分 |
| 401 / 403 | 区分会话失效与权限不足。只让当前令牌的 401 触发重新登录 |
| 404 | 资源不存在或当前主体不可见。头像缺失显示默认头像 |
| 409 | `VERSION_CONFLICT` 时重读，`DATA_CONFLICT` 时核对唯一键与引用。`DAILY_JOURNAL_EXISTS` 时读取 `error.existingJournalId`，核对条目后再增补 |
| 422 | 检查字段约束及业务规则，例如独立新增合同被拒绝。修正输入后再提交 |
| 5xx | 记录路径、状态和请求号。确认写入结果后再重试，日志中排除凭据和业务正文 |

## 常用响应字段

模型名称对应 OpenAPI 的 `components.schemas`。业务字段按当前账号权限和记录类型返回。未授权字段可能缺失，调用方不应从其他页面缓存补回。

| 读取目标 | `data` 内的关键字段 |
|---|---|
| 本人和人员 | `Profile` 有 `roles`、`capabilities`、`enterprise`、`businessTimezone`。管理端 `User` 另有登录名与人员资料，修改时使用 `version` |
| 任务和审核 | `Task` 关注 `reviewStatus`、`completionStatus`、`authorizedAssignments` 和 `allowedActions`。审核决定用审核记录自身的 `version`，与 `taskVersion` 分开 |
| 日历 | `rangeStart`、`rangeEnd`、`tasks`、`totalCount`、`nextCursor`。跨范围查询由 [Android CalendarRepository](../../android/app/src/main/java/com/pandora6ix/app/data/CalendarRepository.kt) 根据窗口另取任务 |
| 日报与导图 | 日报含 `workDate`、`publishedAt`、`author`、`entries`、`tags`。导图含 `companyImportantItems`、`companyTasks`、`personalImportantEntries`、`workEntries`、`statistics` |
| 统计 | `basis=OWN_APPROVED_ASSIGNMENTS`，本人当前已批准执行关系的 `total`、`completed`、`uncompleted` |
| 订单回执 | `submitted`、`batchId` 和 `rows`，另有 `ready`、`imported`、`duplicates`、`errors` 计数。会员期返回 `periods`，含 `startsOn`、`endsOn`、`spending`、`savings` 及 `missingSavingsCount` |
| 日志列表 | `items`、`total`、`nextCursor`、`snapshotToken`。操作详情按权限读取 `before`、`after` 和 `failureReason` |

## 权限与调用示例

下列 HTTP 片段省略公共头。示例标识符、日期和版本需替换为当前环境中的值。管理员与业务角色可叠加，纯管理员不能直接使用员工的任务、日报和 AI 能力。

### 组织、人事与审计

管理员先取组织树，再用父节点 ID 新建部门。人员录入时校验登录名、身份证号与手机号，修改人员要保留完整角色集合。调岗、交接、离职、撤销离职、密码重置各有专用命令。账号交付内容只供授权管理员读取。头像写入限本人或管理员，成员电话另查管理范围。

```http
GET /api/v1/admin/org-units?limit=100

POST /api/v1/admin/org-units
Content-Type: application/json

{"name":"产品研发部","kind":"DEPARTMENT","parentId":"<company-node-id>"}

GET /api/v1/admin/operation-logs?limit=20
GET /api/v1/admin/operation-logs/<log-id>
GET /api/v1/admin/users/<user-id>/personnel-changes
```

创建账号会生成操作日志。从列表的 `data.items` 中取一条记录的 `id` 作为 `<log-id>`。仅创建部门时列表可能为空。

[Web 日志客户端](../../web/src/api/operationLogs.ts)使用 `/admin/operation-logs` 和 `/admin/operation-logs/{id}`。当前 [OpenAPI](../../backend/openapi.json) 的 139 个操作漏列前者，并将后者写成 `/{id}`。生成脚本的 `--check` 只能确认生成结果一致。接入以[控制器](../../backend/src/main/java/com/pandora6ix/backend/controller/OperationLogController.java)为准。

### 任务、标签、日历与审批

业务角色为 `FOUNDER`、`DEPARTMENT_MANAGER`、`TEAM_LEAD`、`EMPLOYEE`。派发候选 `scope=enterprise` 面向全企业在职业务用户，候选列表排除调用者，提交时允许自派。默认 `managed` 供管理者读取管理范围。任务列表支持 `mine/created/managed`，日历使用 `day/week/month`。多个标签取交集，主标签必须包含在标签集合中。创始人和部门负责人可以维护标签。

```http
GET /api/v1/tasks/recipient-candidates?scope=enterprise&limit=20

POST /api/v1/tasks
Content-Type: application/json
Idempotency-Key: sample-personal-01

{"kind":"PERSONAL","title":"整理访谈记录","priorityLevel":3,"timeKind":"ALL_DAY","startDate":"2030-06-01","endDate":"2030-06-01"}

GET /api/v1/calendar?mode=month&anchorDate=2030-06-01
GET /api/v1/task-reviews?scope=pending

POST /api/v1/task-reviews/<review-id>/decision
Content-Type: application/json

{"decision":"APPROVE","expectedVersion":0,"comment":"安排已确认"}
```

201 后读取 `reviewStatus`。创始人直接生效，其他人走直属审核。重复任务编辑先查 `GET /tasks/{id}/scope`，再按 `SINGLE` 或 `THIS_AND_FUTURE` 提交版本集合。任务创建携带 `customerAssignment` 会被拒绝。执行人提交进度用 `{"expectedVersion":1,"progressPercent":60,"note":"已整理初稿"}`。进度 100 不等于完成。完成验收使用 `ACCEPT/REJECT`，创建审核使用 `APPROVE/REJECT`。指定验收人的判定见[任务流程](../requirements/README.md#52-任务审批与时间视图)。

### 日报、首页与提醒

```http
POST /api/v1/personal-daily-items
Content-Type: application/json

{"id":"c4ab15b0-5133-42e6-97e8-6908e0f00e14","date":"2026-12-01","content":"整理材料","done":false}

POST /api/v1/work-logs
Content-Type: application/json

{"workDate":"2026-12-01","entries":[{"clientEntryKey":"entry-1","content":"完成访谈记录整理"}]}

GET /api/v1/work-logs?scope=managed&date=2026-12-01
GET /api/v1/me/important-entry-candidates
GET /api/v1/dashboard
GET /api/v1/statistics
GET /api/v1/notifications?limit=20
POST /api/v1/notifications/<notification-id>/read
```

每日事项限本人，ID 使用小写标准 UUID。示例 `workDate` 请改为企业时区的今天或前两天。日报按工作日唯一，修改按 `entryId` 更新，新增使用稳定的 `clientEntryKey`，删除显式传 `deleteEntryIds`。上级可在可见下属日报提交 `{"content":"请补充结论"}`，只能删除本人留言。公司事项由管理员或创始人发布。推送设备注册传 `installationId` 和 SDK 返回的 `registrationId`，解绑路径使用安装 ID。

### 客户、跟进与权益

客户允许同名。同一租户内独立校验手机号、非空邮箱和来源客户编号（同来源内唯一）。邮箱去除首尾空格后忽略大小写，空邮箱可重复。编辑时排除当前 ID。创建、编辑、批量导入及 `POST /admin/crm/customer-imports/check` 遇到库内冲突返回 `409 CRM_DUPLICATE_CUSTOMERS`，`error.message` 指出字段，批量请求另含 `error.fieldErrors[].rowNumber` 和 `message`。批内联系方式重复同样返回 409，批内来源编号重复沿用 422。预检成功返回 `data.matches=[]`，提交时仍重新校验，不能强制覆盖。

所有客户均为个人。新客户端省略 `customerType`，旧客户端可传 `PERSONAL`。管理列表的同名参数仅兼容此值。创建、修改、查重与导入拒绝其他类型（422），导入不部分写入。该字段不再作为员工可分配的权限。隔离的 `dev2` 接口沿用 `kind`，省略时按 `PERSON` 处理。

```http
POST /api/v1/crm/customers
Content-Type: application/json

{"name":"示例小林","source":"OTHER","sourceCustomerId":"DEMO-01","details":{"phone":"13800000009"}}
```

创建成功返回 201，保存响应中的客户标识、商城编号与版本。客户 CSV 模板依次为客户名称、来源、来源客户编号、联系人、联系电话、电子邮箱、会员编号、是否为会员、会员到期日。旧模板中的类型列须先核对并剔除非个人行，再按新模板导入。

[客户授权](../../backend/src/main/java/com/pandora6ix/backend/service/CustomerRecordAccess.java)中的“客户管理权”指创始人或无业务角色的专职管理员。普通员工兼任管理员不会自动取得完整客户档案。客户建档、导入、联系人分配及活动邀约和会员奖励创建限创始人。查重、编辑基本资料和部门另按管理员或创始人判断。先取 `/crm/customer-capabilities` 及具体客户 `service-context`。

```http
GET /api/v1/crm/customers?keyword=sample&limit=10

PATCH /api/v1/crm/customers/<id>/contacts
Content-Type: application/json

{"expectedVersion":0,"contacts":[{"userId":"<employee-id>","visibleFields":["phone","records:followups"],"serviceInstruction":"确认到访时间","ownerExpiresAt":"2030-06-01T12:00:00+08:00"}]}

POST /api/v1/crm/customers/<id>/followups
Content-Type: application/json

{"requestId":"7411f71c-f7fc-47a7-85e9-4c28048a7710","occurredAt":"2026-12-01T09:00:00+08:00","method":"电话","content":"确认下次到访时间"}

GET /api/v1/admin/crm/customer-timeline?month=2026-12
GET /api/v1/admin/crm/internal-events
GET /api/v1/admin/crm/member-awards
```

`contacts` 是整组提交，首位同时镜像到旧负责人列。旧 `PATCH .../owner` 会重建联系人集合，不能用作增量添加。读取按有效期、本人或下属关系和字段授权裁剪。代看下属记录不授予代填权。跟进和权益使用由获得对应授权的执行人记录。权益定义、启停和联系计划维护使用管理权限。服务端支持历史计划编辑与取消。当前 Web 双栏导航未挂载旧计划维护页。

#### 联系人可见字段

| 范围 | `visibleFields` 接受的字段 |
|---|---|
| 联系与会员资料 | `source`、`contactName`、`phone`、`email`、`membershipNumber`、`isMember`、`membershipExpiresOn` |
| 业务记录 | `records:followups`、`records:entitlements` |
| 订单与物流 | 每个字段加 `mall:` 前缀。订单编号、收货人、手机号、收货地址、交易单号、快递公司、快递单号、商品信息、订单金额、实付金额、本单已省金额、订单状态、下单时间、支付状态 |

`phone` 仅指客户档案电话，`mall:手机号` 仅指收货电话。旧会员等级和状态授权兼容映射到 `isMember`。新提交活动记录、活动参与次数、未中奖次数及旧会员快照字段的授权返回 422。历史联系人中的停用项自动忽略，历史活动仅供有完整客户管理权的人员查询。

### 商城订单

| GET 路径（省略 `/api/v1`） | 返回范围 |
|---|---|
| `/admin/crm/mall-orders?customerId=<id>` | 仅完整客户管理权。合并分页，历史订单不计入周期统计，缺失日期时 `orderedAt` 为 `null` |
| `/crm/customers/<id>` | 管理端使用只读 `orderRecords`，有历史资料或订单时返回。管理端 `details.mallRecords` 保留原始档案，编辑时不能用合并结果覆盖。员工从 `details.mallRecords` 读取裁剪后的新旧订单，无可见内容时不返回该字段 |
| `/crm/customers/<id>/timeline?type=ORDER` | 仅含可见且日期有效的订单。无商品权限时标题为“商城订单”，无编号权限时 `note` 为 `null` |
| `/crm/customers/<id>/service-records/ORDER/<recordId>` | 使用时间线返回的 `recordId`。旧订单使用原数组下标，新订单使用 `mall-` 加归档 ID。`orderRecord` 仅含获授权字段，不可见或整单无可见内容返回 404 |

例如只授予 `["mall:下单时间","mall:订单编号"]`，员工可见下单时间和编号，不能读取商品、金额、地址和电话。撤销或到期后，如无其他有效可见关系，客户、时间线和两类原单链接均返回 404。员工直连管理订单接口返回 403。

Web 解析 Excel 后提交 JSON，每批最多 1000 行。客户档案导入是另一套 `CustomerImport`，每批最多 100 行，需提供来源、来源编号及 `details.phone`（11 位数字），不得附带负责人。

```http
POST /api/v1/admin/crm/mall-orders/preview
Content-Type: application/json

{"rows":[{"rowNumber":2,"savings":"0.00","values":{"用户名称":"cus0001","订单编号":"sample-01","订单金额":"39.90","下单时间":"2026-12-01 09:00:00","支付状态":"已支付","订单状态":"已完成"}}]}
```

核对每行返回的 `READY/DUPLICATE/ERROR` 和原因。Excel 的本单已省金额直接读取，预检只读；缺值需核对源文件。相同订单可补齐原空值，不覆盖已登记非空金额。向同级 `/import` 发送确认的批次。后端重新匹配客户、周期、订单和已省金额，仅归档就绪行。逐行读取 `IMPORTED` 等结果，HTTP 200 不表示全部入库。会员期登记传 `{"startsOn":"2026-01-01"}`，以实际日期为准。

### 劳动合同

管理员用 `POST /admin/users/with-contract`，以 multipart 提交 `user`（[UserCreate](requests.md#usercreate)）、`contract`（[EmploymentContract](requests.md#employmentcontract)）两个 application/json 部分和二进制 `file`。单文件最多 10 MiB。旧的两条独立创建路径会返回 422。替换附件要携带合同当前 `version`。

```bash
curl -H "Authorization: Bearer $TOKEN" -F "file=@sample.docx" "$BASE/crm/contracts/extract-word"
curl -H "Authorization: Bearer $TOKEN" -F "user=@user.json;type=application/json" -F "contract=@contract.json;type=application/json" -F "file=@sample.docx" "$BASE/admin/users/with-contract"
```

这里 `BASE` 包含 `/api/v1`。管理接口限管理员或合同本人读取。移动接口以 `GET /employment-contracts/people` 返回的本人和汇报链下属为准，组长与部门负责人还受组织边界限制。附件下载再次验权。

### AI 探索馆

业务账号可读 `GET /ai/fortune`、`GET /ai/personality/questions`。性格测试每题必须恰选一项，将全部题目的选项 ID 以 `{"optionIds":["<first-option-id>","<next-option-id>"]}` 的结构 提交到 `POST /ai/personality`。塔罗用 `POST /ai/tarot` 和 `{"question":"如何安排学习时间" }`。`POST /ai/career-map` 与 `POST /ai/company-outlook` 无需请求体。问题可能发送至第三方，不输入客户资料。无密钥或上游不可用时可得到本地兜底内容。
