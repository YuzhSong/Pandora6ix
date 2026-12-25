package com.pandora6ix.backend.service;

import static com.pandora6ix.backend.repository.BusinessDb.fields;
import static com.pandora6ix.backend.repository.BusinessDb.id;
import static com.pandora6ix.backend.repository.BusinessDb.number;
import static com.pandora6ix.backend.repository.BusinessDb.str;

import com.pandora6ix.backend.api.BusinessException;
import com.pandora6ix.backend.api.Contracts;
import com.pandora6ix.backend.repository.BusinessDb;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class CrmCustomerService {
    private static final tools.jackson.databind.json.JsonMapper JSON = tools.jackson.databind.json.JsonMapper.builder().build();
    private static final Set<String> SOURCES = Set.of("MALL", "TICKETING", "OFFLINE", "OTHER");
    private static final Pattern SOURCE_ID = Pattern.compile("[A-Za-z0-9._-]{1,128}");
    private static final String GROUP_ORG = """
            CASE WHEN d.id IS NULL OR (o.kind='TEAM' AND o.parent_id=d.id) THEN o.id ELSE d.id END
            """.strip();
    private static final String CUSTOMER_QUERY = "SELECT c.*, d.id AS effective_department_id, u.display_name AS owner_name, "
            + GROUP_ORG + " AS org_unit_id FROM crm_customer c "
            + "LEFT JOIN org_unit d ON d.id=c.department_id AND d.enterprise_id=c.enterprise_id AND d.kind='DEPARTMENT' "
            + "LEFT JOIN app_user u ON u.id=c.owner_user_id AND u.enterprise_id=c.enterprise_id "
            + "LEFT JOIN org_unit o ON o.id=u.org_unit_id AND o.enterprise_id=c.enterprise_id "
            + "WHERE c.enterprise_id=?";
    private final BusinessDb db;
    private final OperationLogService logs;
    private final ScopeService scopeService;

    private record CustomerKey(String source, String sourceCustomerId) {}
    private record ImportRow(int rowNumber, String name, CustomerKey key,
            Contracts.CrmProfileDetails details, String ownerUserId) {}

    public CrmCustomerService(BusinessDb db, OperationLogService logs, ScopeService scopeService) {
        this.db = db;
        this.logs = logs;
        this.scopeService = scopeService;
    }

    @Transactional
    public Map<String, Object> importCustomers(IdentityService.Actor actor, Contracts.CustomerImport command) {
        if (!actor.has("FOUNDER")) throw BusinessException.forbidden();
        var errors = new ArrayList<Map<String, Object>>();
        var rows = validateRows(command.rows(), errors);
        if (!errors.isEmpty()) throw rowErrors(422, "CRM_INVALID_ROWS", "请修正无效的客户行。", errors);

        // Serialize the check and insert for one enterprise. The unique constraint also guards storage.
        lockEnterprise(actor);
        var ownerValidity = new HashMap<String, Boolean>();
        for (ImportRow row : rows) {
            if (row.ownerUserId() != null) errors.add(rowError(row.rowNumber(), "录入客户时不能分配员工，请导入后单独授权。"));
            if (row.ownerUserId() != null && !ownerValidity.computeIfAbsent(row.ownerUserId(), userId -> isActiveOwner(actor, userId))) {
                errors.add(rowError(row.rowNumber(), "请选择本企业在职且启用的服务员工（不含管理员和创始人）。"));
            }
        }
        if (!errors.isEmpty()) throw rowErrors(422, "CRM_INVALID_ROWS", "请修正无效的客户行。", errors);
        checkImportContacts(actor, rows);

        for (ImportRow row : rows) {
            saveDetails(actor, insert(actor, row.name(), row.key(), null, row.ownerUserId()), row.details());
        }
        String batchId = id();
        logs.record(actor, batchId, "CRM_IMPORT", "CRM", "IMPORT", "WEB",
                "导入 " + rows.size() + " 条客户资料", null, fields("importedCount", rows.size()));
        return fields("batchId", batchId, "importedCount", rows.size());
    }

    public Map<String,Object> duplicates(IdentityService.Actor actor,Contracts.CustomerImport command){
        requireAccess(actor);
        var errors=new ArrayList<Map<String,Object>>();var rows=validateRows(command.rows(),errors);
        if(!errors.isEmpty())throw rowErrors(422,"CRM_INVALID_ROWS","请先修正无效客户行。",errors);
        checkImportContacts(actor, rows);
        return fields("matches", List.of());
    }

    private void checkImportContacts(IdentityService.Actor actor, List<ImportRow> rows) {
        var phones = new HashSet<String>();
        var emails = new HashSet<String>();
        var errors = new ArrayList<Map<String, Object>>();
        for (var row : rows) {
            var details = row.details();
            var conflicts = conflicts(actor, row.key(), details, null);
            if (!phones.add(details.phone())) conflicts.add("手机号");
            if (details.email() != null && !emails.add(details.email().toLowerCase(Locale.ROOT))) conflicts.add("邮箱");
            if (!conflicts.isEmpty()) errors.add(rowError(row.rowNumber(), String.join("、", conflicts) + "重复。"));
        }
        if (!errors.isEmpty()) throw rowErrors(409, "CRM_DUPLICATE_CUSTOMERS",
                "第 " + errors.getFirst().get("rowNumber") + " 行" + errors.getFirst().get("message") + "未导入任何记录。", errors);
    }

    private Set<String> conflicts(IdentityService.Actor actor, CustomerKey key, Contracts.CrmProfileDetails details, String self) {
        var conflicts = new LinkedHashSet<String>();
        if (key != null && exists(actor, key)) conflicts.add("该来源的客户编号");
        if (details == null) return conflicts;
        for (var row : db.rows("""
                SELECT id, phone_key = ? AS same_phone, email_key = LOWER(?) AS same_email
                FROM crm_customer WHERE enterprise_id=? AND (phone_key=? OR email_key=LOWER(?))
                """, details.phone(), details.email(), actor.enterpriseId(), details.phone(), details.email())) {
            if (str(row, "id").equals(self)) continue;
            if (Boolean.TRUE.equals(row.get("same_phone"))) conflicts.add("手机号");
            if (Boolean.TRUE.equals(row.get("same_email"))) conflicts.add("邮箱");
        }
        return conflicts;
    }

    private void requireUnique(IdentityService.Actor actor, CustomerKey key, Contracts.CrmProfileDetails details, String self) {
        var conflicts = conflicts(actor, key, details, self);
        if (!conflicts.isEmpty()) throw new BusinessException(409, "CRM_DUPLICATE_CUSTOMERS",
                String.join("、", conflicts) + "已存在，请修改后保存。");
    }

    @Transactional
    public Map<String, Object> create(IdentityService.Actor actor, Contracts.CrmCustomerCreate command) {
        if (!actor.has("FOUNDER")) throw BusinessException.forbidden();
        if (command.ownerUserId() != null) throw BusinessException.invalid("录入客户时不能分配员工，请创建后单独授权。");
        var details = normalizeDetails(command.details());
        var key = new CustomerKey(command.source(), command.sourceCustomerId().toUpperCase(Locale.ROOT));
        lockEnterprise(actor);
        requireUnique(actor, key, details, null);
        requireDepartment(actor, command.departmentId());
        if (command.ownerUserId() != null) {
            actor.admin();
            requireOwner(actor, command.ownerUserId());
        }
        String customerId = insert(actor, command.name().strip(), key, command.departmentId(), command.ownerUserId());
        saveDetails(actor, customerId, details);
        logs.record(actor, customerId, "CRM_CUSTOMER", "CRM", "CREATE", "ANDROID", "新增客户档案", null,
                fields("version", 0, "departmentId", command.departmentId(), "ownerUserId", command.ownerUserId()));
        return detail(actor, customerId);
    }

    @Transactional
    public Map<String, Object> edit(IdentityService.Actor actor, String customerId, Contracts.CrmCustomerEdit command) {
        requireAccess(actor);
        var details = command.details() == null ? null : normalizeDetails(command.details());
        lockEnterprise(actor);
        var before = db.entity("crm_customer", actor.enterpriseId(), customerId);
        requireUnique(actor, null, details, customerId);
        BusinessException.checkVersion(db.update(
                "UPDATE crm_customer SET name=?,version=version+1 WHERE enterprise_id=? AND id=? AND version=?",
                command.name().strip(), actor.enterpriseId(), customerId, command.expectedVersion()));
        saveDetails(actor, customerId, details);
        logs.record(actor, customerId, "CRM_CUSTOMER", "CRM", "UPDATE", "ANDROID", "编辑客户档案",
                fields("version", number(before, "version")), fields("version", command.expectedVersion() + 1));
        return detail(actor, customerId);
    }

    @Transactional
    public Map<String, Object> changeDepartment(IdentityService.Actor actor, String customerId, Contracts.CrmCustomerDepartment command) {
        requireAccess(actor);
        var before = db.entity("crm_customer", actor.enterpriseId(), customerId);
        requireDepartment(actor, command.departmentId());
        BusinessException.checkVersion(db.update(
                "UPDATE crm_customer SET department_id=?,version=version+1 WHERE enterprise_id=? AND id=? AND version=?",
                command.departmentId(), actor.enterpriseId(), customerId, command.expectedVersion()));
        logs.record(actor, customerId, "CRM_CUSTOMER", "CRM", "UPDATE", "WEB", "调整客户归属部门",
                fields("departmentId", str(before, "department_id")), fields("departmentId", command.departmentId()));
        return detail(actor, customerId);
    }

    private void requireDepartment(IdentityService.Actor actor, String departmentId) {
        if (departmentId != null && db.optional("SELECT id FROM org_unit WHERE enterprise_id=? AND id=? AND kind='DEPARTMENT' FOR UPDATE",
                actor.enterpriseId(), departmentId).isEmpty()) {
            throw BusinessException.invalid("请选择当前公司的有效部门。");
        }
    }

    @Transactional
    public Map<String, Object> changeOwner(IdentityService.Actor actor, String customerId, Contracts.CrmCustomerOwner command) {
        if (!actor.has("FOUNDER")) throw BusinessException.forbidden();
        if (command.ownerUserId()!=null && (command.ownerExpiresAt()==null || !command.ownerExpiresAt().isAfter(OffsetDateTime.now()))) {
            throw BusinessException.invalid("请选择未来的联系人有效期。");
        }
        lockEnterprise(actor);
        var before = db.entity("crm_customer", actor.enterpriseId(), customerId);
        var contacts = new CustomerRecordAccess(db,scopeService).readableContacts(actor,before);
        if (contacts.size() > 1)
            throw new BusinessException(409,"CONFLICT","该客户有多位联系人，请使用多联系人界面调整。");
        if (command.ownerUserId() != null) requireOwner(actor, command.ownerUserId());
        var visible = command.ownerUserId() == null ? List.<String>of() : CustomerFieldGrants.validate(command.visibleFields());
        BusinessException.checkVersion(db.update(
                "UPDATE crm_customer SET owner_user_id=?,granted_fields=?,service_instruction=?,owner_expires_at=?,version=version+1 WHERE enterprise_id=? AND id=? AND version=?",
                command.ownerUserId(), String.join(",", visible), command.ownerUserId() == null ? null : command.serviceInstruction(),
                command.ownerUserId()==null ? null : command.ownerExpiresAt(), actor.enterpriseId(), customerId, command.expectedVersion()));
        // Keep the association table in sync with the mirrored single owner.
        db.update("DELETE FROM crm_customer_contact WHERE enterprise_id=? AND customer_id=?", actor.enterpriseId(), customerId);
        if (command.ownerUserId() != null) {
            db.update("INSERT INTO crm_customer_contact(id,enterprise_id,customer_id,user_id,granted_fields,service_instruction,expires_at,version) VALUES(?,?,?,?,?,?,?,0)",
                    id(), actor.enterpriseId(), customerId, command.ownerUserId(), String.join(",", visible),
                    command.serviceInstruction(), command.ownerExpiresAt());
        }
        logs.record(actor, customerId, "CRM_CUSTOMER", "CRM", "UPDATE", "WEB", "调整客户联系人",
                fields("ownerUserId", str(before, "owner_user_id")), fields("ownerUserId", command.ownerUserId(), "visibleFields", visible,"ownerExpiresAt",command.ownerExpiresAt()));
        return detail(actor, customerId);
    }

    @Transactional
    public Map<String, Object> changeContacts(IdentityService.Actor actor, String customerId, Contracts.CrmCustomerContactsCommand command) {
        if (!actor.has("FOUNDER")) throw BusinessException.forbidden();
        lockEnterprise(actor);
        var before = db.entity("crm_customer", actor.enterpriseId(), customerId);
        var contacts = command.contacts() == null ? List.<Contracts.CrmContactEntry>of() : command.contacts();
        Set<String> seen = new HashSet<>();
        for (var contact : contacts) {
            if (contact.ownerExpiresAt() == null || !contact.ownerExpiresAt().isAfter(OffsetDateTime.now()))
                throw BusinessException.invalid("请选择未来的联系人有效期。");
            if (contact.serviceInstruction() == null || contact.serviceInstruction().isBlank())
                throw BusinessException.invalid("服务说明为必填内容。");
            requireOwner(actor, contact.userId());
            if (!seen.add(contact.userId())) throw BusinessException.invalid("同一员工不能重复分配。");
        }
        var normalized = contacts.stream().map(contact ->
                new Contracts.CrmContactEntry(contact.userId(), CustomerFieldGrants.validate(contact.visibleFields()),
                        contact.serviceInstruction().strip(), contact.ownerExpiresAt())).toList();
        BusinessException.checkVersion(db.update(
                "UPDATE crm_customer SET version=version+1 WHERE enterprise_id=? AND id=? AND version=?",
                actor.enterpriseId(), customerId, command.expectedVersion()));
        db.update("DELETE FROM crm_customer_contact WHERE enterprise_id=? AND customer_id=?", actor.enterpriseId(), customerId);
        for (var contact : normalized) {
            db.update("INSERT INTO crm_customer_contact(id,enterprise_id,customer_id,user_id,granted_fields,service_instruction,expires_at,version) VALUES(?,?,?,?,?,?,?,0)",
                    id(), actor.enterpriseId(), customerId, contact.userId(), String.join(",", contact.visibleFields()),
                    contact.serviceInstruction(), contact.ownerExpiresAt());
        }
        // Mirror the first contact into the legacy single-owner columns.
        if (normalized.isEmpty()) {
            db.update("UPDATE crm_customer SET owner_user_id=NULL,granted_fields=NULL,service_instruction=NULL,owner_expires_at=NULL WHERE enterprise_id=? AND id=?",
                    actor.enterpriseId(), customerId);
        } else {
            var primary = normalized.getFirst();
            db.update("UPDATE crm_customer SET owner_user_id=?,granted_fields=?,service_instruction=?,owner_expires_at=? WHERE enterprise_id=? AND id=?",
                    primary.userId(), String.join(",", primary.visibleFields()), primary.serviceInstruction(),
                    primary.ownerExpiresAt(), actor.enterpriseId(), customerId);
        }
        logs.record(actor, customerId, "CRM_CUSTOMER", "CRM", "UPDATE", "WEB", "调整客户联系人（多对多）",
                fields("ownerUserId", str(before, "owner_user_id")),
                fields("contacts", normalized.stream().map(c -> c.userId()).toList()));
        return detail(actor, customerId);
    }

    public Map<String, Object> contacts(IdentityService.Actor actor, String customerId) {
        if (!CustomerRecordAccess.full(actor)) actor.business();
        CustomerContactExpiry.clear(db, actor.enterpriseId());
        var row = db.entity("crm_customer", actor.enterpriseId(), customerId);
        var contacts = new CustomerRecordAccess(db, scopeService).readableContacts(actor,row);
        if (!CustomerRecordAccess.full(actor) && contacts.isEmpty()) throw BusinessException.missing();
        var result = contacts.stream().map(contact ->
                fields("userId", contact.userId(),
                        "visibleFields", contact.grants().stream().sorted().toList(),
                        "serviceInstruction", contact.instruction(),
                        "ownerExpiresAt", OffsetDateTime.parse(contact.expiresAt().replace(' ', 'T')).toInstant().toString())
        ).toList();
        return fields("items", result, "version", number(row, "version"));
    }

    private void requireOwner(IdentityService.Actor actor, String userId) {
        if (!isActiveOwner(actor, userId)) throw BusinessException.invalid("请选择本企业在职且启用的服务员工（不含管理员和创始人）。");
    }

    private boolean isActiveOwner(IdentityService.Actor actor, String userId) {
        return !userId.isBlank() && userId.length() <= 36 && db.optional("""
                SELECT id FROM app_user WHERE enterprise_id=? AND id=? AND status='ACTIVE' AND employment_status='IN_SERVICE'
                AND NOT EXISTS(SELECT 1 FROM user_role ur WHERE ur.enterprise_id=app_user.enterprise_id AND ur.user_id=app_user.id AND ur.role_code IN ('ADMIN','FOUNDER'))
                """, actor.enterpriseId(), userId).isPresent();
    }

    private void lockEnterprise(IdentityService.Actor actor) {
        db.one("SELECT id FROM enterprise WHERE id=? FOR UPDATE", actor.enterpriseId());
    }

    private boolean exists(IdentityService.Actor actor, CustomerKey key) {
        return db.optional("SELECT id FROM crm_customer WHERE enterprise_id=? AND source=? AND source_customer_id=?",
                actor.enterpriseId(), key.source(), key.sourceCustomerId()).isPresent();
    }

    private String insert(IdentityService.Actor actor, String name, CustomerKey key, String departmentId, String ownerUserId) {
        String customerId = id();
        String mallUserId = CrmMallOrders.nextUserId(db, actor.enterpriseId());
        db.update("INSERT INTO crm_customer(id,enterprise_id,name,customer_type,source,source_customer_id,department_id,owner_user_id,mall_user_id) VALUES(?,?,?,?,?,?,?,?,?)",
                customerId, actor.enterpriseId(), name, "PERSONAL", key.source(), key.sourceCustomerId(), departmentId, ownerUserId, mallUserId);
        return customerId;
    }

    private void saveDetails(IdentityService.Actor actor, String customerId, Contracts.CrmProfileDetails details) {
        if (details == null) return;
        if (details.mallRecords() != null) db.update("UPDATE crm_customer SET mall_records=? WHERE enterprise_id=? AND id=?",
                JSON.writeValueAsString(CustomerFieldGrants.records(details.mallRecords())), actor.enterpriseId(), customerId);
        db.update("UPDATE crm_customer SET contact_name=?,phone=?,email=?,membership_number=?,is_member=?,membership_expires_on=?,source_detail=? WHERE enterprise_id=? AND id=?",
                details.contactName(), details.phone(), details.email(), details.membershipNumber(), details.isMember(),
                details.membershipExpiresOn() == null ? null : LocalDate.parse(details.membershipExpiresOn()),
                clean(details.sourceDetail()).isEmpty() ? null : clean(details.sourceDetail()), actor.enterpriseId(), customerId);
    }

    private static Contracts.CrmProfileDetails normalizeDetails(Contracts.CrmProfileDetails details) {
        if (details == null) throw BusinessException.invalid("请填写联系电话（11 位数字）。");
        String contact = clean(details.contactName()), phone = clean(details.phone()), email = clean(details.email());
        String member = clean(details.membershipNumber()), tier = clean(details.membershipTier());
        String status = clean(details.membershipStatus()), expiry = clean(details.membershipExpiresOn());
        if (contact.length() > 128 || member.length() > 128 || tier.length() > 128)
            throw BusinessException.invalid("联系人、会员编号和会员等级各最多 128 字符。");
        if (!phone.matches("[0-9]{11}"))
            throw BusinessException.invalid("联系电话须为 11 位数字。");
        if (!email.isEmpty() && (email.length() > 254 || !email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")))
            throw BusinessException.invalid("电子邮箱格式不正确。");
        if (!status.isEmpty() && !Set.of("ACTIVE", "EXPIRED", "SUSPENDED").contains(status))
            throw BusinessException.invalid("会员状态不正确。");
        boolean isMember = details.isMember() != null ? details.isMember()
                : !member.isEmpty() || !tier.isEmpty() || !status.isEmpty() || !expiry.isEmpty();
        if (!isMember) { member = ""; expiry = ""; }
        if (!expiry.isEmpty()) {
            try {
                if (!expiry.matches("(?!0000)[0-9]{4}-[0-9]{2}-[0-9]{2}"))
                    throw BusinessException.invalid("会员到期日须为有效的 YYYY-MM-DD 日期。");
                LocalDate.parse(expiry);
            } catch (DateTimeParseException exception) {
                throw BusinessException.invalid("会员到期日须为有效的 YYYY-MM-DD 日期。");
            }
        }
        String sourceDetail = clean(details.sourceDetail());
        if (sourceDetail.length() > 256) throw BusinessException.invalid("具体来源最多 256 个字符。");
        return new Contracts.CrmProfileDetails(nullable(contact), nullable(phone), nullable(email), nullable(member),
                null, null, nullable(expiry), CustomerFieldGrants.records(details.mallRecords()), isMember,
                sourceDetail.isEmpty() ? null : sourceDetail);
    }

    private static String nullable(String value) {
        return value.isEmpty() ? null : value;
    }

    private static List<ImportRow> validateRows(List<Contracts.CustomerImportRow> inputs, List<Map<String, Object>> errors) {
        var rows = new ArrayList<ImportRow>();
        var keys = new HashSet<CustomerKey>();
        var lineNumbers = new HashSet<Integer>();
        for (var input : inputs) {
            if (input == null || input.rowNumber() == null || input.rowNumber() < 2 || !lineNumbers.add(input.rowNumber())) {
                errors.add(rowError(null, "导入行号缺失或重复。"));
                continue;
            }
            String name = clean(input.name());
            String source = clean(input.source());
            String sourceId = clean(input.sourceCustomerId());
            String issue = null;
            if (name.isBlank() || name.length() > 128) issue = "客户名称须为 1–128 个字符。";
            else if (input.customerType() != null && !"PERSONAL".equals(input.customerType())) issue = "仅支持个人客户。";
            else if (!SOURCES.contains(source)) issue = "请选择有效的客户来源。";
            else if (!SOURCE_ID.matcher(sourceId).matches()) issue = "来源客户编号须为 1–128 位字母、数字、点、横线或下划线。";
            if (issue != null) {
                errors.add(rowError(input.rowNumber(), issue));
                continue;
            }
            var key = new CustomerKey(source, sourceId.toUpperCase(Locale.ROOT));
            Contracts.CrmProfileDetails details;
            try {
                details = normalizeDetails(input.details());
            } catch (BusinessException exception) {
                errors.add(rowError(input.rowNumber(), exception.getMessage()));
                continue;
            }
            if (keys.add(key)) rows.add(new ImportRow(input.rowNumber(), name, key, details, input.ownerUserId()));
            else errors.add(rowError(input.rowNumber(), "该来源的客户编号在本批次重复。"));
        }
        return rows;
    }

    private static String clean(String value) {
        return value == null ? "" : value.strip();
    }

    private static Map<String, Object> rowError(Integer rowNumber, String message) {
        return fields("field", "rows", "rowNumber", rowNumber, "message", message);
    }

    private static BusinessException rowErrors(int status, String code, String message, List<Map<String, Object>> errors) {
        return new BusinessException(status, code, message, fields("fieldErrors", errors));
    }

    public Map<String, Object> list(IdentityService.Actor actor, String cursor, int limit, String keyword, String departmentId,
            String orgUnitId) {
        return list(actor,cursor,limit,keyword,departmentId,orgUnitId,null,null,null,null,null);
    }

    public Map<String, Object> list(IdentityService.Actor actor, String cursor, int limit, String keyword, String departmentId,
            String orgUnitId, String customerType, String source, String membershipTier, String membershipExpiry, String assignment) {
        return list(actor,cursor,limit,keyword,departmentId,orgUnitId,customerType,source,membershipTier,membershipExpiry,assignment,null);
    }

    public Map<String,Object> capabilities(IdentityService.Actor actor) {
        if (!CustomerRecordAccess.full(actor)) actor.business();
        return fields("canAssignCustomer",actor.has("FOUNDER"),"canViewAll",CustomerRecordAccess.full(actor),
                "canViewSubordinates",actor.businessRank()<3);
    }

    public Map<String, Object> list(IdentityService.Actor actor, String cursor, int limit, String keyword, String departmentId,
            String orgUnitId, String customerType, String source, String membershipTier, String membershipExpiry, String assignment, String ownership) {
        boolean full = CustomerRecordAccess.full(actor);
        if (!full) actor.business();
        CustomerContactExpiry.clear(db,actor.enterpriseId());
        String term = clean(keyword).toLowerCase(Locale.ROOT);
        if (term.length() > 128) throw BusinessException.invalid("客户搜索关键词最多 128 个字符。");
        String selectedScope = ownership == null || ownership.isBlank() ? (full ? "all" : "mine") : ownership;
        if (!Set.of("all","mine","subordinates").contains(selectedScope)) throw BusinessException.invalid("客户范围无效。");
        if (selectedScope.equals("all") && !full || selectedScope.equals("subordinates") && actor.businessRank()>=3) throw BusinessException.forbidden();
        Set<String> owners = new TreeSet<>();
        if (selectedScope.equals("mine")) owners.add(actor.id());
        if (selectedScope.equals("subordinates")) owners.addAll(scopeService.managed(actor));
        String rank = "0";
        String query = CUSTOMER_QUERY.replace("SELECT c.*,", "SELECT "+rank+" AS membership_rank,c.*,");
        List<Object> arguments = new ArrayList<>(List.of(actor.enterpriseId()));
        if (!selectedScope.equals("all")) {
            if (owners.isEmpty()) query += " AND 1=0";
            else {
                String placeholders = Pages.placeholders(owners);
                query += " AND ((c.owner_expires_at>CURRENT_TIMESTAMP AND c.owner_user_id IN ("+placeholders+")) OR EXISTS (SELECT 1 FROM crm_customer_contact cc WHERE cc.enterprise_id=c.enterprise_id AND cc.customer_id=c.id AND cc.expires_at>CURRENT_TIMESTAMP AND cc.user_id IN ("+placeholders+")))";
                arguments.addAll(owners);
                arguments.addAll(owners);
            }
        }
        String scope = actor.enterpriseId() + ":" + actor.id() + ":crm:"+selectedScope+":"+owners;
        // Employee queries cannot probe hidden values by filtering on them.
        if (!full && java.util.stream.Stream.of(departmentId,orgUnitId,customerType,source,membershipTier,membershipExpiry,assignment).anyMatch(value -> value != null && !value.isBlank())) throw BusinessException.forbidden();
        if (customerType != null && !"PERSONAL".equals(customerType)) throw BusinessException.invalid("仅支持个人客户。");
        String[] values = {clean(source),clean(membershipTier),clean(membershipExpiry),clean(assignment)};
        if (!values[0].isEmpty() && !SOURCES.contains(values[0])
                || values[1].length()>128 || !values[2].isEmpty() && !Set.of("ACTIVE","EXPIRING","EXPIRED","NONE").contains(values[2])
                || !values[3].isEmpty() && !Set.of("ASSIGNED","UNASSIGNED").contains(values[3])) throw BusinessException.invalid("客户筛选条件无效。");
        String[] columns = {"c.source","c.membership_tier"};
        for (int index=0;index<columns.length;index++) if (!values[index].isEmpty()) {
            query += " AND " + columns[index] + "=?"; arguments.add(values[index]);
        }
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"));
        switch(values[2]) {
            case "ACTIVE" -> { query += " AND c.membership_expires_on>=?"; arguments.add(today); }
            case "EXPIRING" -> { query += " AND c.membership_expires_on BETWEEN ? AND ?"; arguments.add(today); arguments.add(today.plusDays(30)); }
            case "EXPIRED" -> { query += " AND c.membership_expires_on<?"; arguments.add(today); }
            case "NONE" -> query += " AND c.membership_expires_on IS NULL";
        }
        if (!values[3].isEmpty()) query += " AND c.owner_user_id IS " + (values[3].equals("ASSIGNED") ? "NOT NULL" : "NULL");
        scope += ":filters:" + JSON.writeValueAsString(Arrays.asList(values));
        if (departmentId != null) {
            if (departmentId.isBlank() || departmentId.length() > 36) throw BusinessException.invalid("部门编号无效。");
            if (departmentId.equals("unassigned")) query += " AND d.id IS NULL";
            else {
                query += " AND d.id=?";
                arguments.add(departmentId);
            }
            scope += "-department:" + departmentId;
        }
        if (orgUnitId != null) {
            if (orgUnitId.isBlank() || orgUnitId.length() > 36) throw BusinessException.invalid("组织编号无效。");
            if (orgUnitId.equals("unassigned")) query += " AND (" + GROUP_ORG + ") IS NULL";
            else {
                query += " AND (" + GROUP_ORG + ")=?";
                arguments.add(orgUnitId);
            }
            scope += "-org:" + orgUnitId;
        }
        if (!term.isEmpty()) {
            query += full ? " AND (LOWER(c.name) LIKE ? ESCAPE '!' OR LOWER(c.source_customer_id) LIKE ? ESCAPE '!' OR c.mall_user_id LIKE ? ESCAPE '!')" : " AND LOWER(c.name) LIKE ? ESCAPE '!'";
            String pattern = Pages.like(term);
            if (full) arguments.addAll(List.of(pattern,pattern));
            arguments.add(pattern);
            scope += ":" + term;
        }
        if (limit < 1 || limit > 100) throw BusinessException.invalid("limit must be between 1 and 100.");
        int pageSize = Math.min(limit, 10);
        long totalCount = ((Number) db.one("SELECT COUNT(*) AS total FROM (" + query + ") matched", arguments.toArray()).get("total")).longValue();
        var access = new CustomerRecordAccess(db,scopeService);
        var result = Pages.sqlPage(db, query, arguments, cursor, pageSize, scope,
                List.of("membership_rank", "name", "id"), false, row -> full ? view(row) : employeeView(row, access.readableContacts(actor,row)));
        result.put("totalCount", totalCount);
        result.put("totalPages", Math.max(1L, (totalCount + pageSize - 1) / pageSize));
        result.putAll(capabilities(actor));
        if (full) result.put("membershipTiers", db.rows("SELECT DISTINCT membership_tier FROM crm_customer WHERE enterprise_id=? AND membership_tier IS NOT NULL AND membership_tier<>'' ORDER BY membership_tier",actor.enterpriseId()).stream().map(row -> str(row,"membership_tier")).toList());
        return result;
    }

    public Map<String, Object> detail(IdentityService.Actor actor, String customerId) {
        boolean full = CustomerRecordAccess.full(actor);
        if (!full) actor.business();
        CustomerContactExpiry.clear(db,actor.enterpriseId());
        var row = db.optional(CUSTOMER_QUERY + " AND c.id=?", actor.enterpriseId(), customerId)
                .orElseThrow(BusinessException::missing);
        var access = new CustomerRecordAccess(db, scopeService);
        var contacts = full ? List.<CustomerRecordAccess.Contact>of() : access.readableContacts(actor,row);
        if (!full && contacts.isEmpty()) throw BusinessException.missing();
        var result = view(row);
        result.put("details", fields("contactName", str(row, "contact_name"), "phone", str(row, "phone"),
                "email", str(row, "email"), "membershipNumber", str(row, "membership_number"),
                "isMember", row.get("is_member"),
                "membershipExpiresOn", str(row, "membership_expires_on"),
                "sourceDetail", "OTHER".equals(str(row, "source")) ? str(row, "source_detail") : null));
        var visible = visibleFields(contacts);
        @SuppressWarnings("unchecked") var details = (Map<String,Object>) result.get("details");
        var rawMall = str(row,"mall_records");
        @SuppressWarnings("unchecked") List<Map<String,String>> mall = rawMall == null ? List.of() : JSON.readValue(rawMall,List.class);
        details.put("mallRecords", mall);
        result.put("visibleFields", visible);
        result.put("serviceInstruction", str(row,"service_instruction"));
        if (full) return result;
        var allowed = new LinkedHashMap<String,Object>();
        if (visible.contains("source")) allowed.put("source", str(row,"source"));
        details.forEach((key,value) -> {
            if (key.equals("sourceDetail")) { if (visible.contains("source")) allowed.put(key,value); }
            else if (visible.contains(key)) allowed.put(key,value);
        });
        var filtered = mall.stream().map(record -> {
            var values = new LinkedHashMap<String,String>();
            record.forEach((key,value) -> { if (visible.contains("mall:"+key)) values.put(key,value); });
            return values;
        }).filter(record -> !record.isEmpty()).toList();
        if (!filtered.isEmpty()) allowed.put("mallRecords",filtered);
        var employee = employeeView(row,contacts);
        employee.put("visibleFields",visible);
        employee.put("details",allowed);
        return employee;
    }

    private static List<String> visibleFields(List<CustomerRecordAccess.Contact> contacts) {
        return contacts.stream().flatMap(contact -> contact.grants().stream()).distinct().sorted().toList();
    }

    private static Map<String,Object> employeeView(Map<String,Object> row, List<CustomerRecordAccess.Contact> contacts) {
        var result=fields("id",str(row,"id"),"name",str(row,"name"));
        if (!contacts.isEmpty()) {
            var contact=contacts.getFirst();
            result.putAll(fields("ownerUserId",contact.userId(),"ownerName",contact.name(),
                    "ownerExpiresAt",contact.expiresAt(),"serviceInstruction",contact.instruction()));
            if (contacts.stream().anyMatch(entry -> entry.grants().contains("isMember"))) result.put("isMember",row.get("is_member"));
        }
        return result;
    }

    static void requireAccess(IdentityService.Actor actor) {
        if (!actor.has("FOUNDER")) actor.admin();
    }

    private static Map<String, Object> view(Map<String, Object> row) {
        return fields("id", str(row, "id"), "name", str(row, "name"), "customerType", str(row, "customer_type"),
                "source", str(row, "source"), "sourceCustomerId", str(row, "source_customer_id"), "mallUserId", str(row,"mall_user_id"),
                "departmentId", str(row, "effective_department_id"),
                "orgUnitId", str(row, "org_unit_id"),
                "ownerUserId", str(row, "owner_user_id"), "ownerName", str(row, "owner_name"),
                "ownerExpiresAt",str(row,"owner_expires_at"),
                "isMember", row.get("is_member"), "membershipExpiresOn", str(row, "membership_expires_on"),
                "createdAt", ((OffsetDateTime) row.get("created_at")).toInstant().toString(), "version", number(row, "version"));
    }
}
