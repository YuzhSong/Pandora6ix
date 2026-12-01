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
import java.util.*;
import java.util.regex.Pattern;

@Service
public class CrmCustomerService {
    private static final Set<String> TYPES = Set.of("PERSONAL", "ENTERPRISE");
    private static final Set<String> SOURCES = Set.of("MALL", "TICKETING", "OFFLINE", "OTHER");
    private static final Pattern SOURCE_ID = Pattern.compile("[A-Za-z0-9._-]{1,128}");
    private final BusinessDb db;
    private final OperationLogService logs;

    private record CustomerKey(String source, String sourceCustomerId) {}
    private record ImportRow(int rowNumber, String name, String customerType, CustomerKey key) {}

    public CrmCustomerService(BusinessDb db, OperationLogService logs) {
        this.db = db;
        this.logs = logs;
    }

    @Transactional
    public Map<String, Object> importCustomers(IdentityService.Actor actor, Contracts.CustomerImport command) {
        actor.admin();
        var errors = new ArrayList<Map<String, Object>>();
        var rows = validateRows(command.rows(), errors);
        if (!errors.isEmpty()) throw rowErrors(422, "CRM_INVALID_ROWS", "请修正无效的客户行。", errors);

        // Serialize the check and insert for one enterprise. The unique constraint also guards storage.
        lockEnterprise(actor);
        for (ImportRow row : rows) {
            if (exists(actor, row.key())) {
                errors.add(rowError(row.rowNumber(), "该来源的客户编号已存在。"));
            }
        }
        if (!errors.isEmpty()) throw rowErrors(409, "CRM_DUPLICATE_CUSTOMERS", "批次包含已有客户，未导入任何记录。", errors);

        for (ImportRow row : rows) {
            insert(actor, row.name(), row.customerType(), row.key());
        }
        String batchId = id();
        logs.record(actor, batchId, "CRM_IMPORT", "CRM", "IMPORT", "WEB",
                "导入 " + rows.size() + " 条客户资料", null, fields("importedCount", rows.size()));
        return fields("batchId", batchId, "importedCount", rows.size());
    }

    @Transactional
    public Map<String, Object> create(IdentityService.Actor actor, Contracts.CrmCustomerCreate command) {
        requireAccess(actor);
        var key = new CustomerKey(command.source(), command.sourceCustomerId().toUpperCase(Locale.ROOT));
        lockEnterprise(actor);
        if (exists(actor, key)) throw new BusinessException(409, "CRM_DUPLICATE_CUSTOMERS", "该来源的客户编号已存在。");
        String customerId = insert(actor, command.name().strip(), command.customerType(), key);
        logs.record(actor, customerId, "CRM_CUSTOMER", "CRM", "CREATE", "ANDROID", "新增客户档案", null, fields("version", 0));
        return detail(actor, customerId);
    }

    @Transactional
    public Map<String, Object> edit(IdentityService.Actor actor, String customerId, Contracts.CrmCustomerEdit command) {
        requireAccess(actor);
        var before = db.entity("crm_customer", actor.enterpriseId(), customerId);
        BusinessException.checkVersion(db.update(
                "UPDATE crm_customer SET name=?,customer_type=?,version=version+1 WHERE enterprise_id=? AND id=? AND version=?",
                command.name().strip(), command.customerType(), actor.enterpriseId(), customerId, command.expectedVersion()));
        logs.record(actor, customerId, "CRM_CUSTOMER", "CRM", "UPDATE", "ANDROID", "编辑客户档案",
                fields("version", number(before, "version")), fields("version", command.expectedVersion() + 1));
        return detail(actor, customerId);
    }

    private void lockEnterprise(IdentityService.Actor actor) {
        db.one("SELECT id FROM enterprise WHERE id=? FOR UPDATE", actor.enterpriseId());
    }

    private boolean exists(IdentityService.Actor actor, CustomerKey key) {
        return db.optional("SELECT id FROM crm_customer WHERE enterprise_id=? AND source=? AND source_customer_id=?",
                actor.enterpriseId(), key.source(), key.sourceCustomerId()).isPresent();
    }

    private String insert(IdentityService.Actor actor, String name, String type, CustomerKey key) {
        String customerId = id();
        db.update("INSERT INTO crm_customer(id,enterprise_id,name,customer_type,source,source_customer_id) VALUES(?,?,?,?,?,?)",
                customerId, actor.enterpriseId(), name, type, key.source(), key.sourceCustomerId());
        return customerId;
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
            String type = clean(input.customerType());
            String source = clean(input.source());
            String sourceId = clean(input.sourceCustomerId());
            String issue = null;
            if (name.isBlank() || name.length() > 128) issue = "客户名称须为 1–128 个字符。";
            else if (!TYPES.contains(type)) issue = "请选择个人或企业客户。";
            else if (!SOURCES.contains(source)) issue = "请选择有效的客户来源。";
            else if (!SOURCE_ID.matcher(sourceId).matches()) issue = "来源客户编号须为 1–128 位字母、数字、点、横线或下划线。";
            if (issue != null) {
                errors.add(rowError(input.rowNumber(), issue));
                continue;
            }
            var key = new CustomerKey(source, sourceId.toUpperCase(Locale.ROOT));
            if (keys.add(key)) rows.add(new ImportRow(input.rowNumber(), name, type, key));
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

    public Map<String, Object> list(IdentityService.Actor actor, String cursor, int limit, String keyword) {
        requireAccess(actor);
        String term = clean(keyword).toLowerCase(Locale.ROOT);
        if (term.length() > 128) throw BusinessException.invalid("客户搜索关键词最多 128 个字符。");
        String query = "SELECT * FROM crm_customer WHERE enterprise_id=?";
        List<Object> arguments = new ArrayList<>(List.of(actor.enterpriseId()));
        String scope = actor.enterpriseId() + ":" + actor.id() + ":crm";
        if (!term.isEmpty()) {
            query += " AND (LOWER(name) LIKE ? ESCAPE '!' OR LOWER(source_customer_id) LIKE ? ESCAPE '!')";
            String pattern = Pages.like(term);
            arguments.add(pattern);
            arguments.add(pattern);
            scope += ":" + term;
        }
        return Pages.sqlPage(db, query, arguments, cursor, limit, scope,
                List.of("created_at", "id"), true, CrmCustomerService::view);
    }

    public Map<String, Object> detail(IdentityService.Actor actor, String customerId) {
        requireAccess(actor);
        return view(db.entity("crm_customer", actor.enterpriseId(), customerId));
    }

    static void requireAccess(IdentityService.Actor actor) {
        if (!actor.has("FOUNDER")) actor.admin();
    }

    private static Map<String, Object> view(Map<String, Object> row) {
        return fields("id", str(row, "id"), "name", str(row, "name"), "customerType", str(row, "customer_type"),
                "source", str(row, "source"), "sourceCustomerId", str(row, "source_customer_id"),
                "createdAt", ((OffsetDateTime) row.get("created_at")).toInstant().toString(), "version", number(row, "version"));
    }
}
