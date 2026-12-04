package com.pandora6ix.backend.crm;

import static com.pandora6ix.backend.crm.CrmAccess.*;
import static com.pandora6ix.backend.repository.BusinessDb.*;

import com.pandora6ix.backend.api.BusinessException;
import com.pandora6ix.backend.api.Contracts;
import com.pandora6ix.backend.repository.BusinessDb;
import com.pandora6ix.backend.service.IdentityService;
import com.pandora6ix.backend.service.IdentityService.Actor;
import com.pandora6ix.backend.service.MutationAudit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Service
class CrmContracts {
    private static final int NOTICE_DAYS = 30;

    enum Expiry { UPCOMING, ACTIVE, EXPIRING, EXPIRED }

    record Download(String name, byte[] bytes) {}

    private static final String SELECT = """
            SELECT c.*,u.display_name AS employee_name,o.id AS org_unit_id,d.id AS department_id,d.name AS department_name
            FROM crm_employment_contract c
            JOIN app_user u ON u.enterprise_id=c.enterprise_id AND u.id=c.employee_user_id
            LEFT JOIN org_unit o ON o.enterprise_id=u.enterprise_id AND o.id=u.org_unit_id
            LEFT JOIN org_unit d ON d.enterprise_id=u.enterprise_id AND d.kind='DEPARTMENT'
                AND d.id=CASE WHEN o.kind='DEPARTMENT' THEN o.id WHEN o.kind='TEAM' THEN o.parent_id ELSE NULL END
            """;
    private final BusinessDb db;
    private final MutationAudit audit;
    private final IdentityService identities;
    private final CrmAttachments files;

    CrmContracts(BusinessDb db, MutationAudit audit, IdentityService identities, CrmAttachments files) {
        this.db = db;
        this.audit = audit;
        this.identities = identities;
        this.files = files;
    }

    private Query scope(Actor actor) {
        var query = new Query("c.enterprise_id=?", actor.enterpriseId());
        return actor.has("ADMIN") ? query : query.and("c.employee_user_id=?", actor.id());
    }

    List<Map<String, Object>> list(Actor actor, String search, Expiry expiry, int offset, String departmentId, String orgUnitId) {
        var today = identities.today(actor);
        var deadline = today.plusDays(NOTICE_DAYS);
        var query = scope(actor).search("u.display_name", search);
        if (departmentId != null) {
            if (departmentId.isBlank() || departmentId.length() > 36) throw BusinessException.invalid("部门编号无效。");
            if (departmentId.equals("unassigned")) query.and("d.id IS NULL");
            else query.and("d.id=?", departmentId);
        }
        if (orgUnitId != null) {
            if (orgUnitId.isBlank() || orgUnitId.length() > 36) throw BusinessException.invalid("组织编号无效。");
            if (orgUnitId.equals("unassigned")) query.and("o.id IS NULL");
            else query.and("o.id=?", orgUnitId);
        }
        if (expiry != null) {
            switch (expiry) {
                case EXPIRED -> query.and("c.end_date < ?", today);
                case EXPIRING -> query.and("c.end_date BETWEEN ? AND ?", today, deadline);
                case UPCOMING -> query.and("c.start_date > ? AND c.end_date > ?", today, deadline);
                case ACTIVE -> query.and("c.start_date <= ? AND c.end_date > ?", today, deadline);
            }
        }
        return query.rows(db, SELECT, " ORDER BY c.end_date,c.id OFFSET " + Math.max(0, offset)
                + " ROWS FETCH NEXT 100 ROWS ONLY").stream().map(row -> contractView(row, today)).toList();
    }

    Map<String, Object> get(Actor actor, String id) {
        return contractView(scope(actor).and("c.id=?", id).one(db, SELECT), identities.today(actor));
    }

    private Map<String, Object> contractView(Map<String, Object> row, LocalDate today) {
        var contract = view(row);
        contract.remove("attachmentId");
        var end = LocalDate.parse(str(row, "end_date"));
        var start = LocalDate.parse(str(row, "start_date"));
        Expiry expiry;
        if (end.isBefore(today)) expiry = Expiry.EXPIRED;
        else if (!end.isAfter(today.plusDays(NOTICE_DAYS))) expiry = Expiry.EXPIRING;
        else if (start.isAfter(today)) expiry = Expiry.UPCOMING;
        else expiry = Expiry.ACTIVE;
        contract.put("expiry", expiry.name());
        return contract;
    }

    @Transactional
    public Map<String, Object> save(Actor actor, String id, Contracts.EmploymentContract input) {
        actor.admin();
        if (input.endDate().isBefore(input.startDate())) {
            throw BusinessException.invalid("到期日期不能早于开始日期。");
        }
        if (id == null) {
            db.entity("app_user", actor.enterpriseId(), input.employeeUserId());
            id = id();
            db.update("""
                    INSERT INTO crm_employment_contract(id,enterprise_id,employee_user_id,title,start_date,end_date,notes)
                    VALUES(?,?,?,?,?,?,?)
                    """, id, actor.enterpriseId(), input.employeeUserId(), input.title().trim(), input.startDate(),
                    input.endDate(), optional(input.notes()));
            record(actor, id, "CREATE", "新增劳动合同", null, 0);
        } else {
            var row = db.entity("crm_employment_contract", actor.enterpriseId(), id);
            boolean employeeChanged = !input.employeeUserId().equals(str(row, "employee_user_id"));
            if (employeeChanged) db.entity("app_user", actor.enterpriseId(), input.employeeUserId());
            long version = expectedVersion(input.version());
            BusinessException.checkVersion(db.update("""
                    UPDATE crm_employment_contract SET employee_user_id=?,title=?,start_date=?,end_date=?,notes=?,version=version+1
                    WHERE enterprise_id=? AND id=? AND version=?
                    """, input.employeeUserId(), input.title().trim(), input.startDate(), input.endDate(), optional(input.notes()),
                    actor.enterpriseId(), id, version));
            record(actor, id, "UPDATE", employeeChanged ? "更正劳动合同签约员工" : "编辑劳动合同", version, version + 1);
        }
        return get(actor, id);
    }

    @Transactional
    public Map<String, Object> createWithAttachment(Actor actor, Contracts.EmploymentContract input, MultipartFile file) {
        var created = save(actor, null, input);
        return upload(actor, str(created, "id"), number(created, "version"), file);
    }

    @Transactional
    public Map<String, Object> upload(Actor actor, String id, long requestedVersion, MultipartFile file) {
        actor.admin();
        var row = db.lock("crm_employment_contract", actor.enterpriseId(), id);
        BusinessException.checkVersion(requestedVersion == number(row, "version") ? 1 : 0);
        var saved = files.replace(file, str(row, "attachment_id"));
        BusinessException.checkVersion(db.update("""
                UPDATE crm_employment_contract SET attachment_id=?,attachment_name=?,version=version+1
                WHERE enterprise_id=? AND id=? AND version=?
                """, saved.id(), saved.name(), actor.enterpriseId(), id, requestedVersion));
        record(actor, id, "UPLOAD_ATTACHMENT", "上传劳动合同附件", requestedVersion, requestedVersion + 1);
        return get(actor, id);
    }

    @Transactional
    public Download download(Actor actor, String id) {
        // Authorize before touching storage. Hold the row until the current PDF has been read.
        var row = db.lock("crm_employment_contract", actor.enterpriseId(), id);
        if (!actor.has("ADMIN") && !actor.id().equals(str(row, "employee_user_id"))) {
            throw BusinessException.missing();
        }
        return new Download(str(row, "attachment_name"), files.read(str(row, "attachment_id")));
    }

    private void record(Actor actor, String id, String action, String summary, Long previous, long version) {
        audit.record(actor, id, "EMPLOYMENT_CONTRACT", "CRM", action, summary,
                previous == null ? null : Map.of("version", previous), Map.of("version", version));
    }
}
