package com.pandora6ix.backend.crm;

import static com.pandora6ix.backend.crm.CrmAccess.*;
import static com.pandora6ix.backend.repository.BusinessDb.*;

import com.pandora6ix.backend.api.BusinessException;
import com.pandora6ix.backend.api.Contracts;
import com.pandora6ix.backend.repository.BusinessDb;
import com.pandora6ix.backend.service.IdentityService;
import com.pandora6ix.backend.service.IdentityService.Actor;
import com.pandora6ix.backend.service.MutationAudit;
import com.pandora6ix.backend.service.DirectoryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
class CrmContracts {
    private static final int NOTICE_DAYS = 30;

    enum Expiry { UPCOMING, ACTIVE, EXPIRING, EXPIRED }

    record Download(String name, byte[] bytes) {}

    record DirectoryMember(String id, String displayName, String orgUnitId, String organizationName,
            String departmentId, String departmentName) {}

    record MobileContract(String id, String title, LocalDate startDate, LocalDate endDate,
            Expiry expiry, String attachmentName) {}

    private static final String SELECT = """
            SELECT c.*,COALESCE(u.display_name,c.signer_name) AS employee_name,
                o.id AS org_unit_id,d.id AS department_id,d.name AS department_name
            FROM crm_employment_contract c
            LEFT JOIN app_user u ON u.enterprise_id=c.enterprise_id AND u.id=c.employee_user_id
            LEFT JOIN org_unit o ON o.enterprise_id=u.enterprise_id AND o.id=u.org_unit_id
            LEFT JOIN org_unit d ON d.enterprise_id=u.enterprise_id AND d.kind='DEPARTMENT'
                AND d.id=CASE WHEN o.kind='DEPARTMENT' THEN o.id WHEN o.kind='TEAM' THEN o.parent_id ELSE NULL END
            """;
    private final BusinessDb db;
    private final MutationAudit audit;
    private final IdentityService identities;
    private final CrmAttachments files;
    private final DirectoryService directory;

    CrmContracts(BusinessDb db, MutationAudit audit, IdentityService identities, CrmAttachments files, DirectoryService directory) {
        this.db = db;
        this.audit = audit;
        this.identities = identities;
        this.files = files;
        this.directory = directory;
    }

    private Query scope(Actor actor) {
        var query = new Query("c.enterprise_id=?", actor.enterpriseId());
        return actor.has("ADMIN") ? query : query.and("c.employee_user_id=?", actor.id());
    }

    List<Map<String, Object>> list(Actor actor, String search, Expiry expiry, int offset, String departmentId, String orgUnitId, String employeeUserId, Boolean hasAttachment) {
        var today = identities.today(actor);
        var deadline = today.plusDays(NOTICE_DAYS);
        var query = scope(actor);
        if (employeeUserId != null) {
            if (employeeUserId.isBlank() || employeeUserId.length() > 36) throw BusinessException.invalid("员工编号无效。");
            query.and("c.employee_user_id=?", employeeUserId);
        }
        if (search != null && !search.isBlank()) {
            String term = search.trim();
            query.and("(LOCATE(LOWER(?), LOWER(c.signer_name)) > 0 OR LOCATE(LOWER(?), LOWER(u.display_name)) > 0 OR LOCATE(LOWER(?), LOWER(c.title)) > 0)", term, term, term);
        }
        if (hasAttachment != null) query.and(hasAttachment ? "c.attachment_id IS NOT NULL" : "c.attachment_id IS NULL");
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

    List<DirectoryMember> mobileDirectory(Actor actor) {
        var people = db.rows("""
                SELECT u.id,u.display_name,u.supervisor_user_id,u.org_unit_id,o.kind AS organization_kind,o.name AS organization_name,
                       d.id AS department_id,d.name AS department_name
                FROM app_user u
                LEFT JOIN org_unit o ON o.enterprise_id=u.enterprise_id AND o.id=u.org_unit_id
                LEFT JOIN org_unit d ON d.enterprise_id=u.enterprise_id AND d.kind='DEPARTMENT'
                    AND d.id=CASE WHEN o.kind='DEPARTMENT' THEN o.id WHEN o.kind='TEAM' THEN o.parent_id ELSE NULL END
                WHERE u.enterprise_id=? AND (u.id=? OR u.employment_status='IN_SERVICE')
                ORDER BY COALESCE(d.name,o.name),o.name,u.display_name,u.id
                """, actor.enterpriseId(), actor.id());
        String scopeKind = actor.has("TEAM_LEAD") ? "TEAM" : actor.has("DEPARTMENT_MANAGER") ? "DEPARTMENT" : null;
        String scopeColumn = "TEAM".equals(scopeKind) ? "org_unit_id" : "department_id";
        String scopeId = scopeKind == null ? null : people.stream()
                .filter(person -> actor.id().equals(str(person, "id"))
                        && scopeKind.equals(str(person, "organization_kind")))
                .map(person -> str(person, "org_unit_id"))
                .findFirst().orElse(null);
        var reports = new HashMap<String, List<String>>();
        for (var person : people) {
            if (scopeKind != null && (scopeId == null || !scopeId.equals(str(person, scopeColumn)))) continue;
            reports.computeIfAbsent(str(person, "supervisor_user_id"), ignored -> new ArrayList<>())
                    .add(str(person, "id"));
        }
        var visible = new HashSet<String>();
        var pending = new ArrayDeque<String>();
        visible.add(actor.id());
        pending.add(actor.id());
        while (!pending.isEmpty()) {
            for (var id : reports.getOrDefault(pending.removeFirst(), List.of())) {
                if (visible.add(id)) pending.addLast(id);
            }
        }
        return people.stream().filter(person -> visible.contains(str(person, "id")))
                .map(person -> new DirectoryMember(str(person, "id"), str(person, "display_name"),
                        str(person, "org_unit_id"), str(person, "organization_name"),
                        str(person, "department_id"), str(person, "department_name")))
                .toList();
    }

    private void requireMobileAccess(Actor actor, String employeeId) {
        if (!actor.id().equals(employeeId)
                && mobileDirectory(actor).stream().noneMatch(person -> person.id().equals(employeeId))) {
            throw BusinessException.missing();
        }
    }

    List<MobileContract> mobileContracts(Actor actor, String employeeId) {
        requireMobileAccess(actor, employeeId);
        var today = identities.today(actor);
        return db.rows("""
                SELECT id,title,start_date,end_date,attachment_name
                FROM crm_employment_contract WHERE enterprise_id=? AND employee_user_id=?
                ORDER BY start_date DESC,end_date DESC,id
                """, actor.enterpriseId(), employeeId).stream().map(row -> {
                    var start = LocalDate.parse(str(row, "start_date"));
                    var end = LocalDate.parse(str(row, "end_date"));
                    return new MobileContract(str(row, "id"), str(row, "title"), start, end,
                            expiry(start, end, today), str(row, "attachment_name"));
                }).toList();
    }

    private Map<String, Object> contractView(Map<String, Object> row, LocalDate today) {
        var contract = view(row);
        contract.remove("attachmentId");
        var end = LocalDate.parse(str(row, "end_date"));
        var start = LocalDate.parse(str(row, "start_date"));
        contract.put("expiry", expiry(start, end, today).name());
        return contract;
    }

    private Expiry expiry(LocalDate start, LocalDate end, LocalDate today) {
        if (end.isBefore(today)) return Expiry.EXPIRED;
        if (!end.isAfter(today.plusDays(NOTICE_DAYS))) return Expiry.EXPIRING;
        return start.isAfter(today) ? Expiry.UPCOMING : Expiry.ACTIVE;
    }

    @Transactional
    public Map<String, Object> save(Actor actor, String id, Contracts.EmploymentContract input) {
        actor.admin();
        if (input.endDate().isBefore(input.startDate())) {
            throw BusinessException.invalid("到期日期不能早于开始日期。");
        }
        boolean clearMonthlySalary = Boolean.TRUE.equals(input.clearMonthlySalary());
        if (clearMonthlySalary && input.monthlySalary() != null) {
            throw BusinessException.invalid("清除月度报酬时不能同时填写金额。");
        }
        String employeeId = optional(input.employeeUserId());
        if (id == null) {
            String signer = optional(input.signerName());
            validateSigner(actor, employeeId, signer, null);
            id = id();
            db.update("""
                    INSERT INTO crm_employment_contract(id,enterprise_id,employee_user_id,title,start_date,end_date,notes,
                        signer_name,job_title,duties,work_location,compensation,monthly_salary)
                    VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)
                    """, id, actor.enterpriseId(), employeeId, input.title().trim(), input.startDate(),
                    input.endDate(), optional(input.notes()), signer, optional(input.jobTitle()), optional(input.duties()),
                    optional(input.workLocation()), optional(input.compensation()), input.monthlySalary());
            record(actor, id, "CREATE", "新增合同", null, 0);
        } else {
            var row = db.entity("crm_employment_contract", actor.enterpriseId(), id);
            String previousEmployee = str(row, "employee_user_id");
            if (previousEmployee == null || !Objects.equals(employeeId, previousEmployee)) {
                throw BusinessException.invalid("合同所属员工不可更换，请从该员工档案维护合同。");
            }
            String signer = submittedField(input.signerName(), row, "signer_name");
            validateSigner(actor, employeeId, signer, previousEmployee);
            long version = expectedVersion(input.version());
            BusinessException.checkVersion(db.update("""
                    UPDATE crm_employment_contract SET employee_user_id=?,title=?,start_date=?,end_date=?,notes=?,
                        signer_name=?,job_title=?,duties=?,work_location=?,compensation=?,monthly_salary=?,version=version+1
                    WHERE enterprise_id=? AND id=? AND version=?
                    """, employeeId, input.title().trim(), input.startDate(), input.endDate(), optional(input.notes()),
                    signer, submittedField(input.jobTitle(), row, "job_title"), submittedField(input.duties(), row, "duties"),
                    submittedField(input.workLocation(), row, "work_location"), submittedField(input.compensation(), row, "compensation"),
                    clearMonthlySalary ? null : input.monthlySalary() == null ? row.get("monthly_salary") : input.monthlySalary(),
                    actor.enterpriseId(), id, version));
            record(actor, id, "UPDATE", "编辑合同", version, version + 1);
        }
        return get(actor, id);
    }

    private void validateSigner(Actor actor, String employeeId, String signer, String previousEmployee) {
        if (employeeId == null && signer == null) throw BusinessException.invalid("请填写签约人姓名或选择员工账号。");
        if (employeeId != null && !employeeId.equals(previousEmployee)) db.entity("app_user", actor.enterpriseId(), employeeId);
    }

    private static String submittedField(String input, Map<String, Object> row, String column) {
        return input == null ? str(row, column) : optional(input);
    }

    @Transactional
    public Map<String, Object> createWithAttachment(Actor actor, Contracts.EmploymentContract input, MultipartFile file) {
        var created = save(actor, null, input);
        return upload(actor, str(created, "id"), number(created, "version"), file);
    }

    @Transactional
    public Map<String, Object> createUserWithContract(Actor actor, Contracts.UserCreate user,
            Contracts.EmploymentContract input, MultipartFile file) {
        actor.admin();
        String signer = optional(input.signerName());
        if (signer != null && !signer.equals(user.displayName().trim())) {
            throw BusinessException.invalid("合同签约人姓名须与人员姓名一致，请核对。");
        }
        String jobTitle = optional(user.jobTitle());
        if (optional(input.jobTitle()) != null && !Objects.equals(optional(input.jobTitle()), jobTitle)) {
            throw BusinessException.invalid("合同岗位须与人员岗位一致，请核对。");
        }
        var created = directory.createUser(actor, user);
        var linked = new Contracts.EmploymentContract(str(created, "id"), input.title(), input.startDate(),
                input.endDate(), input.notes(), null, signer == null ? user.displayName().trim() : signer,
                jobTitle, input.duties(), input.workLocation(), input.compensation(), input.monthlySalary(), input.clearMonthlySalary());
        createWithAttachment(actor, linked, file);
        return created;
    }

    @Transactional
    public Map<String, Object> upload(Actor actor, String id, long requestedVersion, MultipartFile file) {
        actor.admin();
        var row = db.lock("crm_employment_contract", actor.enterpriseId(), id);
        if (str(row, "employee_user_id") == null) {
            throw BusinessException.invalid("该历史合同没有所属员工，暂不能维护附件。");
        }
        BusinessException.checkVersion(requestedVersion == number(row, "version") ? 1 : 0);
        var saved = files.replace(file, str(row, "attachment_id"));
        BusinessException.checkVersion(db.update("""
                UPDATE crm_employment_contract SET attachment_id=?,attachment_name=?,version=version+1
                WHERE enterprise_id=? AND id=? AND version=?
                """, saved.id(), saved.name(), actor.enterpriseId(), id, requestedVersion));
        record(actor, id, "UPLOAD_ATTACHMENT", "上传合同附件", requestedVersion, requestedVersion + 1);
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

    @Transactional
    public Download mobileDownload(Actor actor, String id) {
        var row = db.lock("crm_employment_contract", actor.enterpriseId(), id);
        requireMobileAccess(actor, str(row, "employee_user_id"));
        return new Download(str(row, "attachment_name"), files.read(str(row, "attachment_id")));
    }

    private void record(Actor actor, String id, String action, String summary, Long previous, long version) {
        audit.record(actor, id, "EMPLOYMENT_CONTRACT", "CRM", action, summary,
                previous == null ? null : Map.of("version", previous), Map.of("version", version));
    }
}
