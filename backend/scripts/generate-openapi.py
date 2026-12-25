"""Export backend's explicit command records/controller annotations without a server.

Run with --check in CI to detect route/command contract drift. Read model schemas are
maintained here because JDBC projection maps deliberately avoid persistence entities.
Only Python's standard library is required.
"""
from pathlib import Path
import argparse
import json
import re

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "src/main/java/com/pandora6ix/backend"


def split_fields(text):
    level = 0
    start = 0
    parts = []
    for i, char in enumerate(text):
        if char in "(<":
            level += 1
        elif char in ")>":
            level -= 1
        elif char == "," and level == 0:
            parts.append(text[start:i].strip())
            start = i + 1
    parts.append(text[start:].strip())
    return [p for p in parts if p]


def ref(name):
    return {"$ref": f"#/components/schemas/{name}"}


def array(item):
    return {"type": "array", "items": item}


def obj(properties, required=()):
    result = {"type": "object", "properties": properties}
    if required:
        result["required"] = list(required)
    return result


STRING = {"type": "string"}
ID = {"type": "string", "format": "uuid"}
INTEGER = {"type": "integer", "format": "int64"}
BOOLEAN = {"type": "boolean"}
DATE = {"type": "string", "format": "date"}
INSTANT = {"type": "string", "format": "date-time"}
CONTRACT_EXPIRY = {"type": "string", "enum": ["UPCOMING", "ACTIVE", "EXPIRING", "EXPIRED"]}


def nullable(schema):
    return {"anyOf": [schema, {"type": "null"}]}


def java_type(name):
    name = name.removeprefix("Contracts.")
    if name.startswith("List<"):
        return array(java_type(name[5:-1]))
    if name in ("java.util.Map<String,String>", "Map<String,String>"):
        return {"type": "object", "additionalProperties": dict(STRING)}
    if name in ("boolean", "Boolean"):
        return dict(BOOLEAN)
    if name == "String":
        return dict(STRING)
    if name in ("int", "Integer", "Long", "long"):
        return dict(INTEGER)
    if name in ("OffsetDateTime", "java.time.OffsetDateTime"):
        return dict(INSTANT)
    if name == "java.math.BigDecimal":
        return {"type": "number"}
    if name == "LocalDate":
        return dict(DATE)
    if name == "CrmContracts.Expiry":
        return dict(CONTRACT_EXPIRY)
    if name in ("TaskKind", "TimeKind"):
        enum_source = (JAVA / f"domain/task/{name}.java").read_text(encoding="utf-8")
        return {"type": "string", "enum": re.findall(r"\b[A-Z][A-Z_]+\b", enum_source)}
    return ref(name)


def command_schemas():
    source = (JAVA / "api/Contracts.java").read_text(encoding="utf-8")
    schemas = {}
    for match in re.finditer(r"public record (\w+)\(", source):
        start = match.end()
        end = start
        level = 1
        while level:
            if source[end] == "(":
                level += 1
            elif source[end] == ")":
                level -= 1
            end += 1
        properties = {}
        required = []
        for field in split_fields(source[start:end - 1]):
            cleaned = re.sub(r'@\w+(?:\((?:[^"()]|"(?:\\.|[^"\\])*")*\))?\s*', "", field).strip()
            field_type, field_name = cleaned.rsplit(" ", 1)
            schema = java_type(field_type)
            outer_annotations = field.split("List<", 1)[0]
            mandatory = any(annotation in outer_annotations for annotation in ("@NotNull", "@NotBlank", "@NotEmpty"))
            if "@NotBlank" in outer_annotations:
                schema.update(minLength=1, pattern=r"\S")
            if "@NotEmpty" in outer_annotations and field_type.startswith("List<"):
                schema["minItems"] = 1
            if "List<@NotBlank" in field:
                schema["items"].update(minLength=1, pattern=r"\S")
            for annotation, keyword in (("Min", "minimum"), ("Max", "maximum")):
                value = re.search(rf"@{annotation}\((\d+)\)", field)
                if value:
                    schema[keyword] = int(value[1])
            size = re.search(r"@Size\(([^)]+)\)", field)
            if size:
                for side, amount in re.findall(r"(min|max)\s*=\s*(\d+)", size[1]):
                    schema[f'{side}{"Items" if field_type.startswith("List<") else "Length"}'] = int(amount)
            pattern = re.search(r'@Pattern\(regexp\s*=\s*"([^"]+)"\)', field)
            if pattern:
                schema["pattern"] = "^(?:" + pattern[1] + ")$"
            if "password" in field_name.lower():
                schema["writeOnly"] = True
            properties[field_name] = schema if mandatory else nullable(schema)
            if mandatory:
                required.append(field_name)
        schemas[match[1]] = obj(properties, required)
        schemas[match[1]]["additionalProperties"] = False
    login = schemas.get("Login")
    if login:
        login["anyOf"] = [
            {"required": ["accountIdentifier"]},
            {"required": ["enterpriseDomain", "loginName"]},
        ]
    schemas["CrmCustomerOwner"]["description"] = "仅创始人可独立分配联系人；ownerUserId 非空时必须提供未来的 ownerExpiresAt，空联系人表示撤销。"
    schemas["CrmCustomerOwner"]["allOf"] = [{"if": {"required": ["ownerUserId"], "properties": {"ownerUserId": {"type": "string"}}},
        "then": {"required": ["ownerExpiresAt"], "properties": {"ownerExpiresAt": dict(INSTANT)}}}]
    schemas["TaskCreate"]["properties"]["customerAssignment"]["deprecated"] = True
    schemas["TaskCreate"]["properties"]["customerAssignment"]["description"] = "不再支持；请使用独立客户联系人分配接口。非空值返回错误，不创建任务。"
    pay = schemas["EmploymentContract"]["properties"]
    pay["monthlySalary"] = nullable({"type": "number", "minimum": 0, "maximum": 9999999999.99, "multipleOf": 0.01,
        "description": "月薪（人民币元）；编辑时未填表示保留。"})
    pay["clearMonthlySalary"] = nullable({"type": "boolean", "description": "清空月薪；不可同时提交月薪金额。"})
    return schemas


def read_schemas():
    versioned = {"id": ID, "version": INTEGER}
    tag = obj({**versioned, "name": STRING, "colorHex": STRING, "creatorUserId": ID})
    assignment = obj({**versioned, "taskId": ID, "recipientUserId": ID, "recipientName": nullable(STRING),
        "executionStatus": {"type": "string", "enum": ["PENDING_APPROVAL", "ACTIVE", "AWAITING_ACCEPTANCE", "COMPLETED"]},
        "progressPercent": {"type": "integer", "minimum": 0, "maximum": 100},
        "workStatus": {"type": "string", "enum": ["NOT_STARTED", "IN_PROGRESS", "COMPLETED"]}, "allowedWorkStatuses": array(STRING),
        "activatedAt": nullable(INSTANT), "completionSource": nullable({"type": "string", "enum": ["SELF", "CREATOR_ACCEPTANCE"]}),
        "completedByUserId": nullable(ID), "completedAt": nullable(INSTANT), "allowedActions": array(STRING)})
    progress = obj({"id": ID, "assignmentId": ID, "actorUserId": ID, "progressPercent": INTEGER, "note": nullable(STRING), "recordedAt": INSTANT})
    completion = obj({**versioned, "assignmentId": ID, "requestedByUserId": ID, "submittedNote": nullable(STRING), "requestedAt": INSTANT,
        "decision": {"type": "string", "enum": ["PENDING", "ACCEPTED", "REJECTED"]}, "decidedByUserId": nullable(ID), "decisionNote": nullable(STRING), "decidedAt": nullable(INSTANT)})
    task = obj({**versioned, "taskId": ID, "customerId": nullable(ID), "companyWide": BOOLEAN, "creatorUserId": ID, "kind": java_type("TaskKind"), "title": STRING, "description": nullable(STRING),
        "priorityLevel": {"type": "integer", "minimum": 1, "maximum": 5}, "startDate": DATE, "endDate": DATE,
        "timeKind": java_type("TimeKind"), "startTime": nullable(STRING), "endTime": nullable(STRING), "reviewStatus": {"type": "string", "enum": ["PENDING", "APPROVED", "REJECTED"]},
        "primaryTagId": nullable(ID), "tags": array(ref("Tag")), "tagIds": array(ID), "displayColor": nullable(STRING), "createdAt": INSTANT,
        "authorizedAssignments": array(ref("Assignment")), "allowedActions": array(STRING), "reviewId": nullable(ID), "pendingEditReviewId": nullable(ID), "latestProgressNote": nullable(STRING),
        "progressRecords": array(ref("ProgressRecord")), "completionRequests": array(ref("CompletionRequestView")),
        "seriesId": nullable(ID), "recurrenceLabel": nullable(STRING), "occurrenceCount": INTEGER, "occurrenceDate": nullable(DATE)})
    entry = obj({**versioned, "entryId": ID, "journalId": ID, "workLogId": ID, "workDate": DATE, "authorUserId": ID,
        "clientEntryKey": STRING, "content": STRING, "displayOrder": INTEGER, "recordedAt": INSTANT, "eligible": BOOLEAN})
    journal = obj({**versioned, "journalId": ID, "authorUserId": ID, "workDate": DATE, "publishedAt": INSTANT,
        "businessToday": DATE, "allowedActions": array({"type": "string", "enum": ["EDIT", "DELETE"]}),
        "primaryTagId": nullable(ID), "entries": array(ref("WorkEntry")), "tags": array(ref("Tag")), "tagIds": array(ID),
        # 仅日志详情返回：作者姓名、职位、组织与部门
        "author": obj({"id": ID, "displayName": nullable(STRING), "jobTitle": nullable(STRING), "organizationName": nullable(STRING), "departmentName": nullable(STRING)}, ("id",))})
    enterprise = obj({**versioned, "name": STRING, "loginDomain": STRING, "businessTimezone": nullable(STRING), "status": STRING,
        "createdAt": INSTANT, "rootOrgUnitId": ID, "adminUserId": ID})
    org = obj({**versioned, "name": STRING, "kind": {"type": "string", "enum": ["COMPANY", "DEPARTMENT", "TEAM"]}, "parentId": nullable(ID)})
    user = obj({**versioned, "displayName": STRING, "loginName": STRING, "orgUnitId": nullable(ID), "supervisorUserId": nullable(ID),
        "jobTitle": nullable(STRING), "status": STRING, "employmentStatus": {"type": "string", "enum": ["IN_SERVICE", "DEPARTED"]}, "departureDate": nullable(DATE), "roles": array(STRING),
        "gender": nullable({"type": "string", "enum": ["MALE", "FEMALE"]}), "idNumber": nullable(STRING), "phoneNumber": nullable(STRING)},
        ("id", "version", "displayName", "loginName", "roles", "gender", "idNumber", "phoneNumber"))
    profile = obj({**versioned, "displayName": STRING, "name": STRING, "orgUnitId": nullable(ID), "supervisorUserId": nullable(ID),
        "jobTitle": nullable(STRING), "status": STRING, "roles": array(STRING), "businessTimezone": nullable(STRING), "department": nullable(STRING),
        "organization": nullable(ref("OrgUnit")), "enterprise": ref("Enterprise"),
        "capabilities": obj({name: BOOLEAN for name in ("admin", "business", "manage", "createPersonalTasks", "createDelegatedTasks", "reviewTasks", "createTags", "publishCompanyItems")})})
    item = obj({**versioned, "itemId": ID, "publisherUserId": ID, "title": STRING, "content": STRING, "displayOrder": INTEGER, "createdAt": INSTANT})
    selection = obj({"entries": array(ref("WorkEntry")), "hasManualSelection": BOOLEAN, "requiresSelection": BOOLEAN, "candidateCount": INTEGER, "version": INTEGER})
    stats = obj({"total": INTEGER, "completed": INTEGER, "uncompleted": INTEGER, "basis": {"type": "string", "const": "OWN_APPROVED_ASSIGNMENTS"}})
    journalDeleted = obj({"journalId": ID})
    tagDeleted = obj({"tagId": ID})
    notification = obj({"id": ID, "kind": {"type": "string", "enum": ["NEW_TASK", "DEADLINE", "STATUS"]}, "eventType": STRING,
        "taskId": ID, "assignmentId": nullable(ID), "title": STRING, "body": STRING, "dedupeKey": STRING,
        "dueAt": nullable(INSTANT), "createdAt": INSTANT, "readAt": nullable(INSTANT), "resolved": BOOLEAN})
    reviewActor = obj({"id": ID, "displayName": nullable(STRING), "jobTitle": nullable(STRING)}, ("id", "displayName"))
    review = obj({**versioned, "reviewId": ID, "taskId": ID, "reviewerUserId": ID, "submittedByUserId": ID,
        "taskVersion": INTEGER, "currentTaskVersion": INTEGER, "attemptNo": INTEGER, "submittedAt": INSTANT,
        "submittedSnapshot": {"type": "object", "additionalProperties": True},
        "previousSnapshot": {"type": "object", "additionalProperties": True, "description": "上次送审内容，已生效任务取上次批准内容，仅历史可见时返回"},
        "previousRecipients": array(reviewActor),
        "decision": {"type": "string", "enum": ["PENDING", "APPROVED", "REJECTED"]},
        "reviewStatus": {"type": "string", "enum": ["PENDING", "APPROVED", "REJECTED"]},
        "decidedByUserId": nullable(ID), "decisionNote": nullable(STRING), "decidedAt": nullable(INSTANT),
        "reviewKind": {"type": "string", "enum": ["CREATE", "EDIT"]}, "effectiveTaskReviewStatus": STRING,
        "isCurrent": BOOLEAN, "allowedActions": array({"type": "string", "enum": ["APPROVE", "REJECT"]}),
        # 展示名与职位：审批详情要显示"谁申请、谁执行"，只有 userId 无法呈现
        "submittedByName": nullable(STRING), "submittedByJobTitle": nullable(STRING),
        "reviewerName": nullable(STRING), "reviewerJobTitle": nullable(STRING),
        "recipients": array(reviewActor)})
    schemas = {"Tag": tag, "Assignment": assignment, "ProgressRecord": progress, "CompletionRequestView": completion, "Task": task,
        "TaskScope": obj({"items": array(ref("Task"))}, ("items",)),
        "WorkEntry": entry, "Journal": journal, "Enterprise": enterprise, "OrgUnit": org, "User": user, "Profile": profile, "CompanyItem": item, "ImportantSelection": selection, "Statistics": stats,
        "JournalDeleted": journalDeleted, "TagDeleted": tagDeleted,
        "CredentialHandoffPage": obj({"items": array(obj({"personId": ID, "displayName": STRING, "loginName": STRING, "enterpriseDomain": STRING, "status": {"type": "string", "enum": ["AVAILABLE", "CHANGED", "EXPIRED", "UNAVAILABLE"]}, "initialPassword": {"type": "string", "description": "Only present for available temporary credentials."}, "expiresAt": INSTANT}, ("personId", "displayName", "loginName", "enterpriseDomain", "status"))), "nextCursor": {"type": "null"}}, ("items", "nextCursor")),
        "Notification": notification, "UnreadCount": obj({"unreadCount": INTEGER}),
        "JournalDates": obj({"items": array(DATE), "businessToday": DATE}, ("items", "businessToday")),
        "TaskReviewPendingCount": obj({"count": INTEGER}, ("count",)),
        "PushDeviceRegistrationResult": obj({"installationId": STRING, "active": BOOLEAN}, ("installationId", "active")),
        "AssignmentStatusResult": obj({"assignment": ref("Assignment"), "completionRequest": nullable(ref("CompletionRequestView"))}),
        "TaskReview": review, "ReviewDecisionResult": obj({"review": ref("TaskReview"), "task": ref("Task")}),
        "Recipient": obj({"id": ID, "displayName": STRING, "orgUnitId": nullable(ID), "jobTitle": nullable(STRING), "organizationName": nullable(STRING), "departmentId": nullable(ID), "departmentName": nullable(STRING), "relationship": STRING,
                          "businessRank": {**nullable({"type": "integer", "enum": [0, 1, 2, 3]}),
                                           "description": "Highest business role: founder, department manager, team lead, or employee, respectively."}}),
        "MemberContact": obj({"id": ID, "phoneNumber": nullable(STRING)}, ("id", "phoneNumber")),
        "LoginResult": obj({"accessToken": STRING, "tokenType": {"type": "string", "const": "Bearer"}, "expiresAt": INSTANT, "user": ref("Profile")}),
        "ProgressResult": obj({"record": ref("ProgressRecord"), "assignment": ref("Assignment")}),
        "CompletionResult": obj({"request": ref("CompletionRequestView"), "assignment": ref("Assignment")}),
        "Calendar": obj({"mode": {"type": "string", "enum": ["day", "week", "month"]}, "anchorDate": DATE, "rangeStart": DATE, "rangeEnd": DATE,
            "today": DATE, "businessTimezone": STRING, "tasks": array(ref("Task")), "nextCursor": nullable(STRING), "totalCount": INTEGER}),
        "Error": obj({"error": obj({"code": STRING, "message": STRING, "fieldErrors": array(obj({"field": STRING, "message": STRING, "rowNumber": nullable(INTEGER)})), "existingJournalId": ID}, ("code", "message", "fieldErrors")),
            "requestId": STRING, "timestamp": INSTANT, "status": INTEGER, "code": STRING, "message": STRING, "path": STRING}, ("error", "requestId"))}
    schemas["CompletionQueueItem"] = obj({**completion["properties"], "taskId": ID, "taskTitle": STRING, "requesterName": nullable(STRING)})
    for name in ("Tag", "Task", "Journal", "WorkEntry", "CompanyItem", "OrgUnit", "User", "Recipient", "TaskReview", "Notification", "CompletionQueueItem"):
        schemas[name + "Page"] = obj({"items": array(ref(name)), "nextCursor": nullable(STRING), "moreUrl": STRING}, ("items", "nextCursor"))
    personnel_values = obj({"version": nullable(INTEGER), "displayName": nullable(STRING), "loginName": nullable(STRING), "employmentStatus": nullable(STRING), "departureDate": nullable(DATE), "jobTitle": nullable(STRING), "orgUnitId": nullable(ID), "orgUnitName": nullable(STRING), "supervisorUserId": nullable(ID), "supervisorName": nullable(STRING), "roles": array(STRING), "status": nullable(STRING)})
    schemas["PersonnelChangePage"] = obj({"items": array(obj({"id": ID, "userId": ID, "actorUserId": ID, "actorName": nullable(STRING), "actorLoginName": nullable(STRING), "kind": {"type": "string", "enum": ["DEPARTURE", "JOB_CHANGE"]}, "effectiveDate": DATE, "recordedAt": INSTANT, "beforeValues": personnel_values, "afterValues": personnel_values}))}, ("items",))
    log_actor = obj({"id": nullable(ID), "displayName": nullable(STRING), "loginName": nullable(STRING)})
    log_object = obj({"id": nullable(ID), "type": STRING, "label": nullable(STRING)}, ("type",))
    log_record = obj({"id": ID, "occurredAt": INSTANT, "actor": log_actor, "object": log_object, "module": STRING,
        "action": STRING, "source": STRING, "result": {"type": "string", "enum": ["SUCCESS", "FAILURE"]}, "summary": STRING},
        ("id", "occurredAt", "actor", "object", "module", "action", "source", "result", "summary"))
    log_snapshot = nullable(obj({"version": nullable(INTEGER), "fields": array(obj({"key": STRING, "label": STRING, "value": nullable(STRING)}))}, ("version", "fields")))
    log_detail = obj({**log_record, "requestId": nullable(STRING), "failureReason": nullable(STRING), "before": log_snapshot, "after": log_snapshot,
        "versions": array(obj({"logId": ID, "version": nullable(INTEGER), "occurredAt": INSTANT, "actorName": nullable(STRING), "action": STRING}, ("logId", "version", "occurredAt", "action")))},
        ("id", "occurredAt", "actor", "object", "module", "action", "source", "result", "summary", "requestId", "failureReason", "before", "after", "versions"))
    schemas["OperationLogPage"] = obj({"items": array(log_record), "nextCursor": nullable(STRING), "total": INTEGER, "snapshotToken": STRING}, ("items", "nextCursor", "total", "snapshotToken"))
    schemas["OperationLogDetail"] = log_detail
    schemas["ManagerReplacementResult"] = obj({"items": array(ref("User"))}, ("items",))
    # AI 探索馆：统一包装；data 内为确定性字段 + 模型或兜底字段
    def ai_result(feature, data):
        return obj({"feature": {"type": "string", "const": feature}, "aiGenerated": BOOLEAN, "quotaExceeded": BOOLEAN,
            "disclaimer": STRING, "generatedAt": INSTANT, "data": data}, ("feature", "aiGenerated", "quotaExceeded", "disclaimer", "generatedAt", "data"))
    named_count = obj({"name": STRING, "count": INTEGER}, ("name", "count"))
    schemas["AiFortune"] = ai_result("fortune", obj({"date": DATE, "zodiac": nullable(STRING), "zodiacName": nullable(STRING),
        "stars": {"type": "integer", "minimum": 1, "maximum": 5}, "luckyColor": obj({"name": STRING, "hex": STRING}), "keyword": STRING,
        "luckyAction": STRING, "workStars": INTEGER, "socialStars": INTEGER, "inspirationStars": INTEGER,
        "slackIndex": {"type": "integer", "minimum": 0, "maximum": 100}, "message": STRING, "workTip": STRING, "socialTip": STRING, "inspirationTip": STRING}))
    schemas["AiPersonalityQuestions"] = obj({"version": STRING, "questions": array(obj({"id": STRING, "text": STRING,
        "options": array(obj({"id": STRING, "text": STRING}, ("id", "text")))}, ("id", "text", "options")))}, ("version", "questions"))
    schemas["AiPersonality"] = ai_result("personality", obj({"archetype": obj({"key": STRING, "name": STRING, "code": STRING, "emoji": STRING, "tagline": STRING}),
        "dimensions": array(obj({"key": STRING, "name": STRING, "score": {"type": "integer", "minimum": 0, "maximum": 100}})),
        "slackTalent": INTEGER, "headline": STRING, "portrait": STRING, "strengths": array(STRING), "watchouts": array(STRING), "workStyleTip": STRING}))
    schemas["AiTarot"] = ai_result("tarot", obj({"question": nullable(STRING), "cards": array(obj({"position": STRING, "number": INTEGER, "name": STRING,
        "upright": BOOLEAN, "keywords": array(STRING), "reading": STRING})), "summary": STRING, "advice": STRING}))
    schemas["AiCareerMap"] = ai_result("career-map", obj({"empty": BOOLEAN, "guidance": STRING,
        "stats": obj({"windowDays": INTEGER, "journalCount": INTEGER, "entryCount": INTEGER, "taskCount": INTEGER, "completedTaskCount": INTEGER}),
        "topTags": array(named_count), "label": STRING, "summary": STRING,
        "abilities": array(obj({"name": STRING, "level": {"type": "string", "enum": ["HIGH", "MEDIUM", "LOW", "INSUFFICIENT"]}, "evidence": STRING})),
        "routes": array(obj({"key": {"type": "string", "enum": ["A", "B", "C"]}, "title": STRING, "description": STRING, "actions": array(STRING)}))}, ("empty", "stats", "topTags")))
    schemas["AiCompanyOutlook"] = ai_result("company-outlook", obj({"empty": BOOLEAN, "guidance": STRING,
        "stats": obj({"windowDays": INTEGER, "importantItemCount": INTEGER, "taskCount": INTEGER, "completedCount": INTEGER, "inProgressCount": INTEGER, "overdueCount": INTEGER}),
        "topTags": array(named_count), "overview": STRING,
        "scenarios": array(obj({"key": {"type": "string", "enum": ["RAPID", "STEADY", "CHALLENGE"]}, "title": STRING, "developments": STRING,
            "signals": array(STRING), "preparations": array(STRING)}))}, ("empty", "stats", "topTags")))
    comment = obj({"id": ID, "journalId": ID, "authorUserId": ID, "authorName": nullable(STRING), "authorJobTitle": nullable(STRING),
        "content": STRING, "createdAt": INSTANT, "allowedActions": array({"type": "string", "enum": ["DELETE"]})},
        ("id", "journalId", "authorUserId", "content", "createdAt", "allowedActions"))
    schemas["JournalCommentView"] = comment
    schemas["JournalCommentPage"] = obj({"items": array(ref("JournalCommentView")), "canComment": BOOLEAN}, ("items", "canComment"))
    schemas["JournalCommentDeleted"] = obj({"commentId": ID}, ("commentId",))
    schemas["Dashboard"] = obj({"companyImportantItems": ref("CompanyItemPage"), "companyTasks": ref("TaskPage"), "personalImportantEntries": ref("ImportantSelection"), "workEntries": ref("WorkEntryPage"), "statistics": ref("Statistics")})
    customer = {"id": ID, "name": STRING, "customerType": {"type": "string", "enum": ["PERSONAL"]},
        "source": {"type": "string", "enum": ["MALL", "TICKETING", "OFFLINE", "OTHER"]},
        "sourceCustomerId": STRING, "mallUserId": nullable(STRING), "createdAt": INSTANT, "version": INTEGER, "departmentId": nullable(ID), "orgUnitId": nullable(ID),
        "ownerUserId": nullable(ID), "ownerName": nullable(STRING), "ownerExpiresAt": nullable(INSTANT), "isMember": nullable(BOOLEAN), "membershipExpiresOn": nullable(DATE)}
    schemas["CrmCustomer"] = obj(customer, customer)
    full_customer = obj({**customer, "orderRecords": array({"type":"object","additionalProperties":STRING}), "details": ref("CrmProfileDetails"), "visibleFields": array(STRING), "serviceInstruction": nullable(STRING)}, (*customer, "details"))
    assigned_customer = obj({"id": ID, "name": STRING, "ownerUserId": nullable(ID), "ownerName": nullable(STRING), "ownerExpiresAt": nullable(INSTANT), "visibleFields": array(STRING), "serviceInstruction": nullable(STRING), "details": ref("CrmProfileDetails")}, ("id", "name", "details"))
    schemas["CrmCustomerDetail"] = {"anyOf": [full_customer, assigned_customer]}
    assigned_summary = obj({"id": ID, "name": STRING, "ownerUserId": nullable(ID), "ownerName": nullable(STRING), "ownerExpiresAt": nullable(INSTANT), "isMember": nullable(BOOLEAN), "serviceInstruction": nullable(STRING)}, ("id", "name"))
    capabilities={"canAssignCustomer":BOOLEAN,"canViewAll":BOOLEAN,"canViewSubordinates":BOOLEAN}
    schemas["CustomerCapabilities"]=obj(capabilities,capabilities)
    schemas["CrmCustomerPage"] = obj({"totalCount": {"type":"integer","minimum":0}, "totalPages": {"type":"integer","minimum":1}, "items": array({"anyOf": [ref("CrmCustomer"), assigned_summary]}), "nextCursor": nullable(STRING), **capabilities}, ("items", "nextCursor", "totalCount", "totalPages"))
    contact_entry = obj({"userId": ID, "visibleFields": array(STRING), "serviceInstruction": nullable(STRING), "ownerExpiresAt": nullable(INSTANT)}, ("userId",))
    mall_period = obj({"id": STRING, "startsOn": DATE, "endsOn": DATE, "active": BOOLEAN, "spending": STRING, "savings": STRING, "missingSavingsCount": INTEGER, "orderCount": INTEGER},
                     ("id", "startsOn", "endsOn", "active", "spending", "savings", "missingSavingsCount", "orderCount"))
    schemas["CrmMallMembership"] = obj({"mallUserId": nullable(STRING), "periods": array(mall_period)}, ("mallUserId", "periods"))
    order_item = obj({"id": STRING, "customerId": STRING, "customerName": STRING, "mallUserId": nullable(STRING),
                      "orderedAt": nullable(INSTANT), "counted": BOOLEAN, "orderRecord": {"type": "object", "additionalProperties": STRING}},
                     ("id", "customerId", "customerName", "mallUserId", "orderedAt", "counted", "orderRecord"))
    schemas["CrmMallOrderPage"] = obj({"items":array(order_item), "nextCursor":nullable(STRING)}, ("items", "nextCursor"))
    receipt_fields = {key: STRING for key in ("mallUserId", "memberName", "orderNumber", "product", "orderedAt", "amount", "status", "message")}
    receipt_fields.update({key: nullable(STRING) for key in ("customerId", "customerName", "periodStart", "periodEnd", "orderId", "savings")})
    receipt_fields.update(rowNumber=INTEGER, counted=BOOLEAN)
    receipt = {"submitted": BOOLEAN, "batchId": nullable(STRING), "rows": array(obj(receipt_fields, tuple(receipt_fields))),
               "ready": INTEGER, "imported": INTEGER, "duplicates": INTEGER, "errors": INTEGER}
    schemas["CrmMallOrderReceipt"] = obj(receipt, tuple(receipt))
    schemas["CrmCustomerContacts"] = obj({"items": array(contact_entry), "version": INTEGER}, ("items", "version"))
    contract = {"id": ID, "employeeUserId": nullable(ID), "employeeName": STRING, "title": STRING,
        "startDate": DATE, "endDate": DATE, "notes": nullable(STRING), "attachmentName": nullable(STRING),
        "signerName": nullable(STRING), "jobTitle": nullable(STRING), "duties": nullable(STRING),
        "workLocation": nullable(STRING), "compensation": nullable(STRING),
        "monthlySalary": nullable({"type": "number", "description": "月薪（人民币元）"}),
        "version": INTEGER, "expiry": CONTRACT_EXPIRY, "departmentId": nullable(ID), "departmentName": nullable(STRING),
        "orgUnitId": nullable(ID)}
    schemas["EmploymentContractView"] = obj(contract, contract)
    schemas["EmploymentContractList"] = array(ref("EmploymentContractView"))
    contract_member = {"id": ID, "displayName": STRING, "orgUnitId": nullable(ID),
        "organizationName": nullable(STRING), "departmentId": nullable(ID), "departmentName": nullable(STRING)}
    mobile_contract = {key: contract[key] for key in ("id", "title", "startDate", "endDate", "expiry", "attachmentName")}
    schemas["EmploymentContractPeople"] = array(obj(contract_member, contract_member))
    schemas["MobileEmploymentContractList"] = array(obj(mobile_contract, mobile_contract))
    schemas["WordContractText"] = obj({"text": STRING}, ("text",))
    schemas["WordContractPreview"] = obj({"html": STRING}, ("html",))
    schemas["CustomerImportResult"] = obj({"batchId": ID, "importedCount": INTEGER}, ("batchId", "importedCount"))
    activity = {"id": ID, "customerId": ID, "activityType": {"type": "string", "enum": ["VISIT", "SALON", "SERVICE", "OTHER"]},
        "title": STRING, "occurredOn": DATE, "note": nullable(STRING), "createdAt": INSTANT}
    guest = obj({"id": ID, "name": STRING}, ("id", "name"))
    event = obj({"id": ID, "title": STRING, "eventDate": DATE, "location": STRING, "note": nullable(STRING), "guests": array(guest)}, ("id", "title", "eventDate", "location", "guests"))
    award = obj({"id": ID, "customerId": ID, "customerName": STRING, "awardMonth": DATE, "title": STRING, "kind": {"type":"string","enum":["GIFT","DRAW"]}, "valueAmount": {"type":"number"}, "note": nullable(STRING)}, ("id", "customerId", "customerName", "awardMonth", "title", "kind", "valueAmount"))
    for name, row in [("CrmInternalEventPage", event), ("CrmMemberAwardPage", award)]:
        schemas[name] = obj({"items": array(row), "nextCursor": nullable(STRING), "canCreate": BOOLEAN}, ("items", "nextCursor", "canCreate"))
    schemas["CrmRelationshipCreated"] = obj({"id": ID}, ("id",))
    schemas["CrmActivity"] = obj(activity, activity)
    schemas["CrmActivityPage"] = obj({"items": array(ref("CrmActivity")), "nextCursor": nullable(STRING)}, ("items", "nextCursor"))
    entitlement = {"id": ID, "customerId": ID, "kind": {"type": "string", "enum": ["BENEFIT", "SERVICE"]},
        "title": STRING, "note": nullable(STRING), "status": {"type": "string", "enum": ["PENDING", "COMPLETED"]},
        "createdAt": INSTANT, "completedAt": nullable(INSTANT), "version": INTEGER, "enabled": BOOLEAN}
    schemas["CrmEntitlement"] = obj(entitlement, entitlement)
    schemas["CrmEntitlementPage"] = obj({"items": array(ref("CrmEntitlement")), "nextCursor": nullable(STRING)}, ("items", "nextCursor"))
    service_record = {"id": ID, "customerId": ID, "occurredAt": INSTANT, "occurredOn": DATE, "createdAt": INSTANT,
        "executorUserId": nullable(ID), "executorName": nullable(STRING), "recorderUserId": nullable(ID), "recorderName": nullable(STRING), "method": STRING,
        "content": STRING, "feedback": nullable(STRING), "outcome": nullable(STRING), "nextContactAt": nullable(INSTANT),
        "activityId": nullable(ID), "activityType": STRING, "title": STRING, "note": nullable(STRING), "kind": STRING,
        "status": STRING, "result": STRING, "entitlementId": ID, "dueAt":INSTANT,"instruction":STRING,"enabled":BOOLEAN,"version":INTEGER,"completedFollowupId":nullable(ID), "orderRecord": {"type":"object","additionalProperties":dict(STRING)}}
    schemas["CustomerServiceRecord"] = obj(service_record, ("id", "customerId", "createdAt"))
    schemas["CustomerServicePage"] = obj({"items": array(ref("CustomerServiceRecord")), "nextCursor": nullable(STRING)}, ("items", "nextCursor"))
    timeline_record = {"id": STRING, "type": {"type":"string","enum":["FOLLOWUP","ACTIVITY","SERVICE","ORDER"]}, "recordId": STRING,
        "occurredAt": INSTANT, "createdAt": INSTANT, "title": STRING, "note": nullable(STRING), "executorName": nullable(STRING)}
    schemas["CustomerTimelinePage"] = obj({"items":array(obj(timeline_record,timeline_record)),"nextCursor":nullable(STRING)}, ("items","nextCursor"))
    schemas["CustomerServiceContext"] = obj({"canManage":BOOLEAN,"canAssignCustomer":BOOLEAN,"collections":array(STRING),"executorUserId":nullable(ID),
        "people":array(obj({"id":ID,"displayName":STRING,"loginName":STRING},("id","displayName","loginName"))),"nextContactAt":nullable(INSTANT)}, ("canManage","collections","executorUserId","people","nextContactAt"))
    plan={"id":ID,"customerId":ID,"dueAt":INSTANT,"instruction":STRING,"executorUserId":ID,"executorName":STRING,"status":{"type":"string","enum":["PENDING","COMPLETED","CANCELLED"]},"version":INTEGER,"createdAt":INSTANT,"overdue":BOOLEAN,"sourceFollowupId":nullable(ID),"completedFollowupId":nullable(ID)}
    schemas["CrmContactPlan"]=obj(plan,("id","customerId","dueAt","instruction","executorUserId","executorName","status","version","createdAt","overdue"))
    schemas["CrmContactPlanPage"]=obj({"items":array(ref("CrmContactPlan")),"nextCursor":nullable(STRING)},("items","nextCursor"))
    schemas["CrmEntitlementAvailability"]=obj({"id":ID,"enabled":BOOLEAN,"version":INTEGER},("id","enabled","version"))
    schemas["CustomerDuplicateCheck"]=obj({"matches":array(obj({"rowNumber":INTEGER,"customerId":ID,"name":STRING},("rowNumber","customerId","name")))},("matches",))
    management={"id":STRING,"recordId":STRING,"type":{"type":"string","enum":["FOLLOWUP","ACTIVITY","SERVICE","ENTITLEMENT","ORDER","PLAN"]},"customerId":ID,"customerName":STRING,"occurredAt":nullable(INSTANT),"createdAt":INSTANT,"title":STRING,"note":nullable(STRING),"executorUserId":nullable(ID),"executorName":nullable(STRING),"status":nullable(STRING),"nextContactAt":nullable(INSTANT)}
    schemas["CrmManagementRecordPage"]=obj({"items":array(obj(management,management)),"nextCursor":nullable(STRING)},("items","nextCursor"))
    schemas["CrmCustomerTimelineBoard"]=obj({"items":array(obj({"id":ID,"name":STRING,"ownerName":nullable(STRING)},("id","name","ownerName"))),"events":schemas["CrmManagementRecordPage"]["properties"]["items"],"month":STRING,"nextCursor":nullable(STRING)},("items","events","month","nextCursor"))
    daily_item = {"id": ID, "date": DATE, "content": STRING, "done": BOOLEAN,
        "endDate": DATE, "startMinute": nullable(INTEGER), "endMinute": nullable(INTEGER)}
    schemas["PersonalDailyItem"] = obj(daily_item, daily_item)
    schemas["PersonalDailyItemPage"] = obj({"items": array(ref("PersonalDailyItem")),
        "nextCursor": nullable(STRING)}, ("items", "nextCursor"))
    schemas["PersonalDailyItemDeleted"] = obj({"id": ID, "deleted": BOOLEAN}, ("id", "deleted"))
    return schemas


RESPONSES = {
    ("GET", "/admin/crm/internal-events"): "CrmInternalEventPage",
    ("POST", "/admin/crm/internal-events"): "CrmRelationshipCreated",
    ("GET", "/admin/crm/member-awards"): "CrmMemberAwardPage",
    ("POST", "/admin/crm/member-awards"): "CrmRelationshipCreated",
    ("GET", "/admin/crm/customer-timeline"): "CrmCustomerTimelineBoard",
    ("POST", "/admin/crm/customer-imports/check"): "CustomerDuplicateCheck",
    ("GET", "/admin/crm/records"): "CrmManagementRecordPage",
    ("GET", "/crm/my-contact-plans"): "CrmContactPlanPage",
    ("GET", "/crm/customers/{id}/contact-plans"): "CrmContactPlanPage",
    ("POST", "/crm/customers/{id}/contact-plans"): "CrmContactPlan",
    ("PATCH", "/crm/customers/{id}/contact-plans/{planId}"): "CrmContactPlan",
    ("POST", "/crm/customers/{id}/contact-plans/{planId}/cancel"): "CrmContactPlan",
    ("PATCH", "/crm/customers/{id}/entitlements/{entitlementId}/enabled"): "CrmEntitlementAvailability",

    ("GET", "/personal-daily-items"): "PersonalDailyItemPage",
    ("GET", "/personal-daily-items/{id}"): "PersonalDailyItem",
    ("POST", "/personal-daily-items"): "PersonalDailyItem",
    ("PUT", "/personal-daily-items/{id}"): "PersonalDailyItem",
    ("DELETE", "/personal-daily-items/{id}"): "PersonalDailyItemDeleted",
    ("GET", "/crm/contracts"): "EmploymentContractList",
    ("GET", "/employment-contracts/people"): "EmploymentContractPeople",
    ("GET", "/employment-contracts/people/{id}"): "MobileEmploymentContractList",
    ("GET", "/employment-contracts/{id}/word-preview"): "WordContractPreview",
    ("POST", "/crm/contracts"): "EmploymentContractView",
    ("POST", "/crm/contracts/with-attachment"): "EmploymentContractView",
    ("POST", "/admin/users/with-contract"): "User",
    ("POST", "/crm/contracts/extract-word"): "WordContractText",
    ("GET", "/crm/contracts/{id}"): "EmploymentContractView",
    ("PUT", "/crm/contracts/{id}"): "EmploymentContractView",
    ("PUT", "/crm/contracts/{id}/attachment"): "EmploymentContractView",
    ("POST", "/admin/crm/customer-imports"): "CustomerImportResult",
    ("GET", "/crm/customer-capabilities"): "CustomerCapabilities",
    ("GET", "/admin/crm/mall-orders"): "CrmMallOrderPage",
    ("POST", "/admin/crm/mall-orders/preview"): "CrmMallOrderReceipt",
    ("POST", "/admin/crm/mall-orders/import"): "CrmMallOrderReceipt",
    ("GET", "/admin/crm/customers/{id}/mall-membership"): "CrmMallMembership",
    ("POST", "/admin/crm/customers/{id}/mall-membership"): "CrmMallMembership",
    ("GET", "/crm/customers"): "CrmCustomerPage",
    ("GET", "/crm/customers/{id}"): "CrmCustomerDetail",
    ("POST", "/crm/customers"): "CrmCustomerDetail",
    ("PATCH", "/crm/customers/{id}"): "CrmCustomerDetail",
    ("PATCH", "/crm/customers/{id}/department"): "CrmCustomerDetail",
    ("PATCH", "/crm/customers/{id}/owner"): "CrmCustomerDetail",
    ("GET", "/crm/customers/{id}/contacts"): "CrmCustomerContacts",
    ("PATCH", "/crm/customers/{id}/contacts"): "CrmCustomerDetail",
    ("GET", "/crm/customers/{id}/service-context"): "CustomerServiceContext",
    ("GET", "/crm/customers/{id}/followups"): "CustomerServicePage",
    ("POST", "/crm/customers/{id}/followups"): "CustomerServiceRecord",
    ("GET", "/crm/customers/{id}/entitlements/{entitlementId}/uses"): "CustomerServicePage",
    ("POST", "/crm/customers/{id}/entitlements/{entitlementId}/uses"): "CustomerServiceRecord",
    ("GET", "/crm/customers/{id}/timeline"): "CustomerTimelinePage",
    ("GET", "/crm/customers/{id}/service-records/{type}/{recordId}"): "CustomerServiceRecord",
    ("GET", "/crm/customers/{id}/activities"): "CrmActivityPage",
    ("POST", "/crm/customers/{id}/activities"): "CrmActivity",
    ("GET", "/crm/customers/{id}/entitlements"): "CrmEntitlementPage",
    ("POST", "/crm/customers/{id}/entitlements"): "CrmEntitlement",
    ("PATCH", "/crm/customers/{id}/entitlements/{entitlementId}/status"): "CrmEntitlement",
    ("GET", "/users/{id}/contact"): "MemberContact",
    ("POST", "/push-devices"): "PushDeviceRegistrationResult",
    ("DELETE", "/push-devices/{installationId}"): "PushDeviceRegistrationResult",
    ("POST", "/admin/users/{id}/manager-replacement"): "ManagerReplacementResult",
    ("POST", "/admin/users/{id}/departure"): "User",
    ("POST", "/admin/users/{id}/departure-reversal"): "User",
    ("POST", "/admin/users/{id}/job-change"): "User",
    ("GET", "/admin/users/{id}/personnel-changes"): "PersonnelChangePage",
    # OperationLogController declares its base path on @RequestMapping, so the
    # lightweight parser sees only the method-level paths.
    ("GET", "/"): "OperationLogPage", ("GET", "/{id}"): "OperationLogDetail",
    ("GET", "/admin/credential-handoffs"): "CredentialHandoffPage",
    ("POST", "/auth/login"): "LoginResult", ("GET", "/me"): "Profile", ("POST", "/admin/enterprise-initializations"): "Enterprise",
    ("GET", "/admin/enterprise"): "Enterprise", ("PATCH", "/admin/enterprise"): "Enterprise",
    ("GET", "/admin/org-units"): "OrgUnitPage", ("POST", "/admin/org-units"): "OrgUnit", ("PATCH", "/admin/org-units/{id}"): "OrgUnit",
    ("GET", "/admin/users"): "UserPage", ("POST", "/admin/users"): "User", ("PATCH", "/admin/users/{id}"): "User",
    ("POST", "/admin/users/{id}/password-reset"): "User",
    ("GET", "/tags"): "TagPage", ("POST", "/tags"): "Tag", ("PATCH", "/tags/{id}"): "Tag",
    ("GET", "/tasks/recipient-candidates"): "RecipientPage", ("GET", "/tasks"): "TaskPage", ("POST", "/tasks"): "Task", ("GET", "/tasks/{id}"): "Task", ("PATCH", "/tasks/{id}"): "Task",
    ("PATCH", "/task-assignments/{id}/status"): "AssignmentStatusResult",
    ("GET", "/tasks/{id}/scope"): "TaskScope", ("POST", "/tasks/{id}/scoped-edit"): "Task", ("POST", "/tasks/{id}/scoped-status"): "Task",
    ("POST", "/tasks/recurring"): "Task", ("POST", "/tasks/{id}/complete"): "Assignment", ("POST", "/task-assignments/{id}/progress-records"): "ProgressResult",
    ("POST", "/task-assignments/{id}/completion-requests"): "CompletionResult", ("POST", "/task-completion-requests/{id}/decision"): "CompletionResult",
    ("GET", "/task-reviews"): "TaskReviewPage", ("GET", "/task-reviews/{id}"): "TaskReview", ("POST", "/task-reviews/{id}/decision"): "ReviewDecisionResult",
    ("GET", "/task-reviews/pending-count"): "TaskReviewPendingCount",
    ("GET", "/task-completion-requests"): "CompletionQueueItemPage", ("GET", "/task-completion-requests/pending-count"): "TaskReviewPendingCount",
    ("GET", "/work-logs/dates"): "JournalDates", ("GET", "/calendar"): "Calendar", ("GET", "/work-logs"): "JournalPage", ("POST", "/work-logs"): "Journal", ("GET", "/work-logs/{id}"): "Journal", ("PATCH", "/work-logs/{id}"): "Journal", ("DELETE", "/work-logs/{id}"): "JournalDeleted",
    ("DELETE", "/tags/{id}"): "TagDeleted",
    ("GET", "/work-log-entries/{id}"): "WorkEntry", ("GET", "/me/important-entry-candidates"): "WorkEntryPage", ("GET", "/me/important-entries"): "ImportantSelection", ("PUT", "/me/important-entries"): "ImportantSelection",
    ("GET", "/company-important-items"): "CompanyItemPage", ("POST", "/company-important-items"): "CompanyItem", ("GET", "/company-important-items/{id}"): "CompanyItem", ("PATCH", "/company-important-items/{id}"): "CompanyItem",
    ("GET", "/dashboard"): "Dashboard", ("GET", "/dashboard/task-items"): "TaskPage", ("GET", "/statistics"): "Statistics",
    ("GET", "/notifications"): "NotificationPage", ("GET", "/notifications/unread-count"): "UnreadCount",
    ("POST", "/notifications/{id}/read"): "Notification",
    ("GET", "/work-logs/{id}/comments"): "JournalCommentPage", ("POST", "/work-logs/{id}/comments"): "JournalCommentView",
    ("DELETE", "/work-log-comments/{id}"): "JournalCommentDeleted",
    ("GET", "/ai/fortune"): "AiFortune", ("GET", "/ai/personality/questions"): "AiPersonalityQuestions",
    ("POST", "/ai/personality"): "AiPersonality", ("POST", "/ai/tarot"): "AiTarot",
    ("POST", "/ai/career-map"): "AiCareerMap", ("POST", "/ai/company-outlook"): "AiCompanyOutlook",
}

# 二进制响应（不套 {data, requestId} 信封）
BINARY_RESPONSES = {
    ("GET", "/users/{id}/avatar"): ("image/jpeg", "image/png", "image/webp"),
    ("GET", "/crm/contracts/{id}/attachment"): ("application/pdf", "application/msword", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    ("GET", "/employment-contracts/{id}/attachment"): ("application/pdf",),
}


def generate():
    document = {"openapi": "3.1.0", "info": {"title": "Pandora6ix confirmed backend APIs", "version": "0.2.0",
        "description": "Implementation on backend-syz, including confirmed direct-supervisor task review. Reserved inbox and unresolved Q-01–09 are excluded. Read backend/ANDROID_INTEGRATION.md for current Android contracts."},
        "servers": [{"url": "/api/v1"}], "security": [{"bearerAuth": []}], "paths": {},
        "components": {"securitySchemes": {"bearerAuth": {"type": "http", "scheme": "bearer"}, "bootstrapSecret": {"type": "apiKey", "in": "header", "name": "X-Bootstrap-Token"}},
            "schemas": {**command_schemas(), **read_schemas()}}}
    count = 0
    controllers = [*(JAVA / "controller").glob("*Controller.java"), JAVA / "crm/CrmContractController.java"]
    for file in sorted(controllers):
        if file.name == "HealthController.java":
            continue
        source = file.read_text(encoding="utf-8")
        for method in re.finditer(r'@(Get|Post|Patch|Put|Delete)Mapping\((?:value\s*=\s*)?"([^"]+)"(?:,\s*consumes\s*=\s*[\w.]+)?\)\s*(?:@ResponseStatus\(([^)]+)\)\s*)?public\s+\S+\s+(\w+)\((.*?)\)\s*\{', source, re.S):
            verb, path, status, name, params = method.groups()
            verb = verb.upper()
            no_body = (verb, path) in (("POST", "/auth/logout"), ("POST", "/me/password"),
                                       ("DELETE", "/admin/org-units/{id}"), ("PUT", "/users/{id}/avatar"))
            status_code = "204" if no_body else "201" if status and "CREATED" in status else "200"
            operation = {"operationId": file.stem + "_" + name, "tags": [file.stem.replace("Controller", "")], "parameters": [], "responses": {}}
            if path == "/auth/login":
                operation["security"] = []
            if path == "/admin/enterprise-initializations":
                operation["security"] = [{"bootstrapSecret": []}]
            multipart_parts = {}
            part_encodings = {}
            for parameter in split_fields(params):
                command = re.search(r"@RequestBody\s+Contracts\.(\w+)", parameter)
                if command:
                    operation["requestBody"] = {"required": True, "content": {"application/json": {"schema": ref(command[1])}}}
                    continue
                part = re.search(r'@RequestPart\("([^"]+)"\)\s+(\S+)', parameter)
                if part:
                    part_name, part_type = part.groups()
                    multipart_parts[part_name] = {"type": "string", "format": "binary"} if part_type == "MultipartFile" else java_type(part_type)
                    part_encodings[part_name] = {"contentType": "application/pdf, application/msword, application/vnd.openxmlformats-officedocument.wordprocessingml.document" if part_type == "MultipartFile" else "application/json"}
                    continue
                if "@PathVariable" in parameter:
                    field_name = parameter.rsplit(" ", 1)[1]
                    operation["parameters"].append({"name": field_name, "in": "path", "required": True, "schema": STRING})
                elif "@RequestParam" in parameter or "@RequestHeader" in parameter:
                    header = "@RequestHeader" in parameter
                    cleaned = re.sub(r"@\w+(?:\([^)]*\))?\s*", "", parameter)
                    field_type, field_name = cleaned.strip().rsplit(" ", 1)
                    if field_type == "MultipartFile":
                        multipart_parts[field_name] = {"type": "string", "format": "binary"}
                        continue
                    override = re.search(r'value\s*=\s*"([^"]+)"', parameter)
                    default = re.search(r'defaultValue\s*=\s*"([^"]+)"', parameter)
                    schema = java_type(field_type)
                    if default:
                        schema["default"] = int(default[1]) if field_type == "int" else default[1]
                    if field_name == "customerType":
                        schema = {"type": "string", "enum": ["PERSONAL"]}
                    if field_name == "limit":
                        schema.update(minimum=1, maximum=100)
                    operation["parameters"].append({"name": override[1] if override else field_name, "in": "header" if header else "query",
                        "required": re.search(r"required\s*=\s*false", parameter) is None and default is None, "schema": schema})
            if multipart_parts:
                content = {"schema": obj(multipart_parts, multipart_parts)}
                if part_encodings:
                    content["encoding"] = part_encodings
                operation["requestBody"] = {"required": True, "content": {"multipart/form-data": content}}
            success = {"description": "Successful command/read; 201 task submission remains PENDING."}
            if (verb, path) in BINARY_RESPONSES:
                # 头像等二进制响应直接输出字节流，不套统一信封
                success["content"] = {mime: {"schema": {"type": "string", "format": "binary"}}
                                      for mime in BINARY_RESPONSES[(verb, path)]}
            elif not no_body:
                response = RESPONSES[(verb, path)]
                success["content"] = {"application/json": {"schema": obj({"data": ref(response), "requestId": STRING}, ("data", "requestId"))}}
            operation["responses"][status_code] = success
            errors = (400, 401, 403, 404, 409, 422, 500)
            if (verb, path) in {("GET", "/admin/credential-handoffs"), ("POST", "/admin/users"), ("POST", "/admin/users/{id}/password-reset")}:
                errors += (503,)
            if (verb, path) == ("GET", "/admin/credential-handoffs"):
                success["headers"] = {"Cache-Control": {"description": "no-store, private", "schema": STRING}}
                operation["description"] = "Company ADMIN only. Returns temporary credentials only while available; employee-selected passwords are never returned."
            if (verb, path) == ("GET", "/users/{id}/contact"):
                success["headers"] = {"Cache-Control": {"description": "no-store", "schema": STRING}}
                operation["description"] = "Business managers only. Read the telephone of one active member in the caller's existing enterprise and management scope. Unavailable members use uniform 404. Candidate lists never expose phone numbers."
            for error in errors:
                operation["responses"][str(error)] = {"description": "Structured error; unavailable private objects use uniform 404.", "content": {"application/json": {"schema": ref("Error")}}}
            if verb == "POST" and path in {"/crm/contracts", "/crm/contracts/with-attachment"}:
                operation["deprecated"] = True
                operation["description"] = "Disabled. First contracts must be created atomically through /admin/users/with-contract; these legacy routes return 422."
                operation["responses"].pop(status_code, None)
            if verb == "PUT" and path == "/crm/contracts/{id}":
                operation["description"] = "Maintain an existing contract. employeeUserId must equal its saved owner and cannot be cleared or reassigned."
            if path == "/crm/customers/{id}/activities":
                operation["description"] = "Historical activities are readable by full CRM managers only."
                if verb == "POST":
                    operation["deprecated"] = True
                    operation["description"] = "Activity grants are retired. New employee activity submissions are forbidden."
                    operation["responses"].pop(status_code, None)
            if verb == "POST" and path in {"/crm/customers/{id}/followups", "/crm/customers/{id}/entitlements/{entitlementId}/uses"}:
                operation["description"]="Employee execution only; ADMIN/FOUNDER cannot submit results. Current customer assignment and collection grant are enforced. Executor must be the authenticated employee."
            if path.startswith("/admin/crm/") or (verb in {"POST","PATCH"} and ("contact-plans" in path or path.endswith("/enabled") or path.endswith("/entitlements"))):
                operation["description"]="ADMIN/FOUNDER management only. Arrange and read customer service; no proxy submission of execution results."
            if path in ("/admin/crm/internal-events", "/admin/crm/member-awards"):
                operation["description"] = "FOUNDER only for writes; full CRM access required for reads."
            if (verb, path) in {("POST", "/crm/customers"), ("PATCH", "/crm/customers/{id}"),
                                ("POST", "/admin/crm/customer-imports"), ("POST", "/admin/crm/customer-imports/check")}:
                access = {"/admin/crm/customer-imports": "FOUNDER only. ",
                          "/admin/crm/customer-imports/check": "ADMIN or FOUNDER. No conflicts returns matches: []. ",
                          "/crm/customers": "FOUNDER only. "}.get(path, "ADMIN or FOUNDER. ")
                operation["description"] = access + ("Names may repeat. Phone, nonblank trimmed case-insensitive email and "
                    "source plus customer number are independently unique per tenant. Existing conflicts return 409 "
                    "CRM_DUPLICATE_CUSTOMERS. Imports are atomic and include row errors.")
            if verb == "GET" and path == "/admin/crm/mall-orders":
                operation["description"] = "Full CRM access only. Archived orders and embedded history are paginated together. Undated rows have null orderedAt."
            if verb == "GET" and path == "/crm/customers/{id}":
                operation["description"] = "Managers read merged orderRecords separately from editable legacy details.mallRecords. Contacts receive only granted order fields in details.mallRecords."
            document["paths"].setdefault(path, {})[verb.lower()] = operation
            count += 1
    # 4 = 无响应体的命令数（退出/改密/删除组织/设置头像）
    expected = len(RESPONSES) + len(BINARY_RESPONSES) + 3
    if count != expected:
        raise RuntimeError(f"Controller parser omitted routes: {count} vs {expected}")
    # Resolve every local schema reference before exporting; JSON syntax alone is insufficient.
    stack = [document]
    while stack:
        value = stack.pop()
        if isinstance(value, dict):
            if "$ref" in value:
                reference = value["$ref"]
                target = document
                if not reference.startswith("#/"):
                    raise RuntimeError(f"Unexpected external schema reference: {reference}")
                for key in reference[2:].split("/"):
                    target = target[key]
            stack.extend(value.values())
        elif isinstance(value, list):
            stack.extend(value)
    return json.dumps(document, ensure_ascii=False, indent=2) + "\n", count


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    text, count = generate()
    destination = ROOT / "openapi.json"
    if args.check:
        if not destination.exists() or destination.read_text(encoding="utf-8") != text:
            raise SystemExit("openapi.json is stale; run scripts/generate-openapi.py")
    else:
        destination.write_text(text, encoding="utf-8")
    print(f"OpenAPI contract: {count} operations; {'verified' if args.check else 'exported'}.")
