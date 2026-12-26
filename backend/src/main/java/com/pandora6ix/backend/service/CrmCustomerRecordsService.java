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
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

@Service
public class CrmCustomerRecordsService {
    private final BusinessDb db;
    private final OperationLogService logs;
    private final CustomerRecordAccess access;

    public CrmCustomerRecordsService(BusinessDb db, OperationLogService logs, CustomerRecordAccess access) {
        this.db = db;
        this.logs = logs;
        this.access = access;
    }

    public Map<String, Object> activities(IdentityService.Actor actor, String customerId, String cursor, int limit) {
        access.require(actor, customerId, "activities", false);
        return Pages.sqlPage(db, "SELECT * FROM crm_customer_activity WHERE enterprise_id=? AND customer_id=?",
                List.of(actor.enterpriseId(), customerId), cursor, limit, scope(actor, customerId, "activities"),
                List.of("occurred_on", "id"), true, CrmCustomerRecordsService::activity);
    }

    @Transactional
    public Map<String, Object> createActivity(IdentityService.Actor actor, String customerId, Contracts.CrmActivityCreate command) {
        access.requireExecutor(actor);
        access.require(actor, customerId, "activities", true);
        var executor = access.executor(actor, command.executorUserId());
        String recordId = id();
        db.update("INSERT INTO crm_customer_activity(id,enterprise_id,customer_id,activity_type,title,occurred_on,note,executor_user_id,executor_name,recorder_user_id) VALUES(?,?,?,?,?,?,?,?,?,?)",
                recordId, actor.enterpriseId(), customerId, command.activityType(), command.title().strip(), command.occurredOn(), note(command.note()), str(executor,"id"), str(executor,"display_name"), actor.id());
        logs.record(actor, recordId, "CRM_ACTIVITY", "CRM", "CREATE", "ANDROID", "登记客户活动", null, fields("customerId", customerId));
        return activity(db.entity("crm_customer_activity", actor.enterpriseId(), recordId));
    }

    public Map<String, Object> entitlements(IdentityService.Actor actor, String customerId, String cursor, int limit) {
        access.require(actor, customerId, "entitlements", false);
        return Pages.sqlPage(db, "SELECT * FROM crm_customer_entitlement WHERE enterprise_id=? AND customer_id=?",
                List.of(actor.enterpriseId(), customerId), cursor, limit, scope(actor, customerId, "entitlements"),
                List.of("created_at", "id"), true, CrmCustomerRecordsService::entitlement);
    }

    @Transactional
    public Map<String, Object> createEntitlement(IdentityService.Actor actor, String customerId, Contracts.CrmEntitlementCreate command) {
        if (!CustomerRecordAccess.full(actor)) throw BusinessException.forbidden();
        access.require(actor, customerId, "entitlements", true);
        String recordId = id();
        db.update("INSERT INTO crm_customer_entitlement(id,enterprise_id,customer_id,kind,title,note) VALUES(?,?,?,?,?,?)",
                recordId, actor.enterpriseId(), customerId, command.kind(), command.title().strip(), note(command.note()));
        logs.record(actor, recordId, "CRM_ENTITLEMENT", "CRM", "CREATE", "WEB", "登记客户权益或服务", null,
                fields("customerId", customerId, "status", "PENDING", "version", 0));
        return entitlement(db.entity("crm_customer_entitlement", actor.enterpriseId(), recordId));
    }

    @Transactional
    public Map<String, Object> changeEntitlementStatus(IdentityService.Actor actor, String customerId, String entitlementId,
            Contracts.CrmEntitlementStatus command) {
        access.requireExecutor(actor);
        access.require(actor, customerId, "entitlements", true);
        var before = db.one("SELECT * FROM crm_customer_entitlement WHERE enterprise_id=? AND customer_id=? AND id=? FOR UPDATE",
                actor.enterpriseId(), customerId, entitlementId);
        long version = number(before, "version");
        BusinessException.checkVersion(version == command.expectedVersion() ? 1 : 0);
        String previousStatus = str(before, "status");
        if (previousStatus.equals(command.status())) return entitlement(before);

        OffsetDateTime completedAt = "COMPLETED".equals(command.status()) ? OffsetDateTime.now(ZoneOffset.UTC) : null;
        BusinessException.checkVersion(db.update(
                "UPDATE crm_customer_entitlement SET status=?,completed_at=?,version=version+1 WHERE enterprise_id=? AND customer_id=? AND id=? AND version=?",
                command.status(), completedAt, actor.enterpriseId(), customerId, entitlementId, version));
        logs.record(actor, entitlementId, "CRM_ENTITLEMENT", "CRM", "UPDATE", "ANDROID", "更新客户权益或服务状态",
                fields("customerId", customerId, "status", previousStatus, "version", version),
                fields("customerId", customerId, "status", command.status(), "version", version + 1));
        return entitlement(db.entity("crm_customer_entitlement", actor.enterpriseId(), entitlementId));
    }

    private static String scope(IdentityService.Actor actor, String customerId, String collection) {
        return actor.enterpriseId() + ":" + actor.id() + ":crm:" + collection + ":" + customerId;
    }

    private static String note(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static String instant(Map<String, Object> row, String column) {
        var value = (OffsetDateTime) row.get(column);
        return value == null ? null : value.toInstant().toString();
    }

    private static Map<String, Object> activity(Map<String, Object> row) {
        return fields("id", str(row, "id"), "customerId", str(row, "customer_id"), "activityType", str(row, "activity_type"),
                "title", str(row, "title"), "occurredOn", str(row, "occurred_on"), "note", str(row, "note"),
                "executorUserId", str(row,"executor_user_id"), "executorName", str(row,"executor_name"), "recorderUserId",str(row,"recorder_user_id"),
                "createdAt", instant(row, "created_at"));
    }

    private static Map<String, Object> entitlement(Map<String, Object> row) {
        return fields("id", str(row, "id"), "customerId", str(row, "customer_id"), "kind", str(row, "kind"),
                "title", str(row, "title"), "note", str(row, "note"), "enabled",row.get("enabled"), "status", str(row, "status"),
                "createdAt", instant(row, "created_at"), "completedAt", instant(row, "completed_at"), "version", number(row, "version"));
    }
}
