package com.pandora6ix.backend.service;

import com.pandora6ix.backend.api.BusinessException;
import com.pandora6ix.backend.repository.BusinessDb;
import com.pandora6ix.backend.api.Contracts;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.*;

import static com.pandora6ix.backend.repository.BusinessDb.*;

@Service
@Profile("!dev2")
public class CrmRelationshipService {
    private final BusinessDb db;
    private final OperationLogService logs;

    public CrmRelationshipService(BusinessDb db, OperationLogService logs) {
        this.db = db;
        this.logs = logs;
    }

    private static void reader(IdentityService.Actor actor) {
        if (!CustomerRecordAccess.full(actor)) throw BusinessException.forbidden();
    }

    private static void founder(IdentityService.Actor actor) {
        if (!actor.has("FOUNDER")) throw BusinessException.forbidden();
    }

    private static String search(String keyword) {
        if (keyword.length() > 128) throw BusinessException.invalid("搜索内容过长。");
        return Pages.like(keyword.strip().toLowerCase(Locale.ROOT));
    }

    private static LocalDate monthStart(String value) {
        if (!value.matches("[0-9]{4}-[0-9]{2}") || value.startsWith("0000"))
            throw BusinessException.invalid("月份须为有效的 YYYY-MM。");
        try {
            return YearMonth.parse(value).atDay(1);
        } catch (DateTimeParseException error) {
            throw BusinessException.invalid("月份须为有效的 YYYY-MM。");
        }
    }

    private static void awardKind(String kind) {
        if (!Set.of("GIFT", "DRAW").contains(kind)) throw BusinessException.invalid("权益类型无效。");
    }

    public Map<String, Object> events(IdentityService.Actor actor, String keyword, LocalDate from, LocalDate to,
                                      String cursor, int limit) {
        reader(actor);
        String pattern = search(keyword);
        String sql = """
                SELECT e.id,e.title,e.event_date,e.location,e.note FROM crm_internal_event e
                WHERE e.enterprise_id=? AND (
                    LOWER(e.title) LIKE ? ESCAPE '!' OR LOWER(e.location) LIKE ? ESCAPE '!' OR EXISTS (
                        SELECT 1 FROM crm_internal_event_guest g
                        JOIN crm_customer c ON c.enterprise_id=g.enterprise_id AND c.id=g.customer_id
                        WHERE g.enterprise_id=e.enterprise_id AND g.event_id=e.id AND LOWER(c.name) LIKE ? ESCAPE '!'
                    )
                )
                """;
        var filters = new ArrayList<Object>(List.of(actor.enterpriseId(), pattern, pattern, pattern));
        if (from != null && to != null && from.isAfter(to))
            throw BusinessException.invalid("结束日期不能早于开始日期。");
        if (from != null) { sql += " AND e.event_date>=?"; filters.add(from); }
        if (to != null) { sql += " AND e.event_date<=?"; filters.add(to); }
        var page = Pages.sqlPage(db, sql, filters,
                cursor, limit, actor.enterpriseId() + ":" + actor.id() + ":internal-events:" + keyword + ":" + from + ":" + to,
                List.of("event_date", "id"), true, BusinessDb::view);
        @SuppressWarnings("unchecked")
        var items = (List<Map<String, Object>>) page.get("items");
        if (!items.isEmpty()) {
            var args = new ArrayList<Object>();
            args.add(actor.enterpriseId());
            for (var item : items) args.add(item.get("id"));
            String slots = String.join(",", Collections.nCopies(items.size(), "?"));
            var guests = db.rows("""
                    SELECT g.event_id,c.id,c.name FROM crm_internal_event_guest g
                    JOIN crm_customer c ON c.enterprise_id=g.enterprise_id AND c.id=g.customer_id
                    WHERE g.enterprise_id=? AND g.event_id IN (
                    """ + slots + ") ORDER BY c.name,c.id", args.toArray());
            var byEvent = new HashMap<String, List<Map<String, Object>>>();
            for (var guest : guests) {
                byEvent.computeIfAbsent(str(guest, "event_id"), ignored -> new ArrayList<>())
                        .add(fields("id", str(guest, "id"), "name", str(guest, "name")));
            }
            for (var item : items) item.put("guests", byEvent.getOrDefault(String.valueOf(item.get("id")), List.of()));
        }
        page.put("canCreate", actor.has("FOUNDER"));
        return page;
    }

    @Transactional
    public Map<String, Object> createEvent(IdentityService.Actor actor, Contracts.CrmInternalEventCreate input) {
        founder(actor);
        if (input.eventDate().getYear() < 1 || input.eventDate().getYear() > 9999)
            throw BusinessException.invalid("活动日期无效。");
        var guests = new LinkedHashSet<>(input.customerIds());
        for (String customerId : guests) db.entity("crm_customer", actor.enterpriseId(), customerId);
        String eventId = id();
        db.update("""
                INSERT INTO crm_internal_event(id, enterprise_id, title, event_date, location, note)
                VALUES(?,?,?,?,?,?)
                """, eventId, actor.enterpriseId(), input.title().strip(), input.eventDate(),
                input.location().strip(), input.note());
        for (String customerId : guests) {
            db.update("INSERT INTO crm_internal_event_guest(enterprise_id,event_id,customer_id) VALUES(?,?,?)",
                    actor.enterpriseId(), eventId, customerId);
        }
        logs.record(actor, eventId, "CRM_INTERNAL_EVENT", "CRM", "CREATE", "WEB",
                "创建内部活动", null, fields("guestCount", guests.size()));
        return fields("id", eventId);
    }

    public Map<String, Object> awards(IdentityService.Actor actor, String keyword, String month, String kind,
                                      String customerId, String cursor, int limit) {
        reader(actor);
        String pattern = search(keyword);
        String sql = """
                SELECT r.id,r.customer_id,c.name customer_name,r.award_month,r.kind,r.title,r.value_amount,r.note
                FROM crm_member_award r JOIN crm_customer c ON c.enterprise_id=r.enterprise_id AND c.id=r.customer_id
                WHERE r.enterprise_id=? AND (LOWER(c.name) LIKE ? ESCAPE '!' OR LOWER(r.title) LIKE ? ESCAPE '!')
                """;
        var args = new ArrayList<Object>(List.of(actor.enterpriseId(), pattern, pattern));
        if (!month.isBlank()) {
            sql += " AND r.award_month=?";
            args.add(monthStart(month));
        }
        if (!kind.isBlank()) {
            awardKind(kind);
            sql += " AND r.kind=?";
            args.add(kind);
        }
        if (!customerId.isBlank()) {
            sql += " AND r.customer_id=?";
            args.add(customerId);
        }
        var page = Pages.sqlPage(db, sql, args, cursor, limit,
                actor.enterpriseId() + ":" + actor.id() + ":member-awards:" + List.of(keyword, month, kind, customerId),
                List.of("award_month", "id"), true, BusinessDb::view);
        page.put("canCreate", actor.has("FOUNDER"));
        return page;
    }

    @Transactional
    public Map<String, Object> createAward(IdentityService.Actor actor, Contracts.CrmMemberAwardCreate input) {
        founder(actor);
        awardKind(input.kind());
        var month = monthStart(input.month());
        db.entity("crm_customer", actor.enterpriseId(), input.customerId());
        String awardId = id();
        db.update("""
                INSERT INTO crm_member_award(id,enterprise_id,customer_id,award_month,kind,title,value_amount,note)
                VALUES(?,?,?,?,?,?,?,?)
                """, awardId, actor.enterpriseId(), input.customerId(), month, input.kind(), input.title().strip(),
                input.valueAmount(), input.note());
        logs.record(actor, awardId, "CRM_MEMBER_AWARD", "CRM", "CREATE", "WEB",
                "登记会员权益", null, fields("customerId", input.customerId(), "kind", input.kind()));
        return fields("id", awardId);
    }
}
