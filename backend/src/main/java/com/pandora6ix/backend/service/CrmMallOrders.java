package com.pandora6ix.backend.service;

import com.pandora6ix.backend.api.BusinessException;
import com.pandora6ix.backend.api.Contracts;
import com.pandora6ix.backend.repository.BusinessDb;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;

import static com.pandora6ix.backend.repository.BusinessDb.*;

@Service
public class CrmMallOrders {
    static final ZoneId MALL_ZONE = ZoneId.of("Asia/Shanghai");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TypeReference<Map<String,String>> ORDER_FIELDS = new TypeReference<>() {};
    private static final TypeReference<List<Map<String,String>>> LEGACY_ORDERS = new TypeReference<>() {};
    private static final Pattern USER_ID = Pattern.compile("cus[0-9]{4,20}");
    private static final Pattern AMOUNT = Pattern.compile("[0-9]{1,15}(?:\\.[0-9]{1,2})?");
    private static final String SAVINGS_FIELD = "本单已省金额";
    private static final Set<String> PAID = Set.of("已支付", "支付成功");
    private static final Set<String> COUNTABLE_ORDER_STATUS = Set.of("已完成", "已支付", "待发货", "已发货", "待收货", "交易成功");
    private static final List<String> IDENTITY_FIELDS = CustomerFieldGrants.MALL.subList(7, CustomerFieldGrants.MALL.size());

    private final BusinessDb db;
    private final OperationLogService logs;

    public CrmMallOrders(BusinessDb db, OperationLogService logs) {
        this.db = db;
        this.logs = logs;
    }

    private static void requireManager(IdentityService.Actor actor) {
        if (!CustomerRecordAccess.full(actor)) throw BusinessException.forbidden();
    }

    private void lock(String enterprise) {
        db.one("SELECT id FROM enterprise WHERE id=? FOR UPDATE", enterprise);
    }

    private Map<String,Object> customer(IdentityService.Actor actor, String id) {
        return db.one("SELECT * FROM crm_customer WHERE enterprise_id=? AND id=? AND customer_type='PERSONAL'", actor.enterpriseId(), id);
    }

    // Customer creation already holds the enterprise lock.
    static String nextUserId(BusinessDb db, String enterprise) {
        var max = db.one("""
                SELECT COALESCE(MAX(CAST(SUBSTRING(mall_user_id,4) AS DECIMAL(20,0))),-1) AS n
                FROM crm_customer WHERE enterprise_id=? AND mall_user_id IS NOT NULL
                """, enterprise);
        String next = ((BigDecimal) max.get("n")).toBigIntegerExact().add(java.math.BigInteger.ONE).toString();
        if (next.length() > 20) throw BusinessException.invalid("商城客户编号已用尽。");
        return "cus" + "0".repeat(Math.max(0,4-next.length())) + next;
    }

    @Transactional
    public Map<String,Object> addPeriod(IdentityService.Actor actor, String id, LocalDate start) {
        requireManager(actor);
        String enterprise = actor.enterpriseId();
        lock(enterprise);
        customer(actor, id);
        if (start.isBefore(LocalDate.of(1900,1,1)) || start.isAfter(LocalDate.now(MALL_ZONE))) {
            throw BusinessException.invalid("会员生效日必须在今天或之前。");
        }
        LocalDate end = start.plusYears(1);
        if (db.optional("""
                SELECT id FROM crm_mall_membership_period
                WHERE enterprise_id=? AND customer_id=? AND starts_on<? AND ends_before>?
                LIMIT 1
                """, enterprise, id, end, start).isPresent()) {
            throw new BusinessException(409, "CONFLICT", "该区间与已有会员周期重叠。");
        }
        db.update("INSERT INTO crm_mall_membership_period(id,enterprise_id,customer_id,starts_on,ends_before) VALUES(?,?,?,?,?)",
                id(), enterprise, id, start, end);
        db.update("""
                UPDATE crm_customer SET is_member=TRUE,
                    membership_expires_on=CASE WHEN membership_expires_on > ? THEN membership_expires_on ELSE ? END,
                    version=version+1 WHERE enterprise_id=? AND id=?
                """, end.minusDays(1), end.minusDays(1), enterprise, id);
        logs.record(actor, id, "CRM_CUSTOMER", "CRM", "UPDATE", "WEB", "登记会员周期", null, fields("startsOn",start,"endsBefore",end));
        return membership(actor, id);
    }

    public Map<String,Object> membership(IdentityService.Actor actor, String id) {
        requireManager(actor);
        var customer = customer(actor, id);
        LocalDate today = LocalDate.now(MALL_ZONE);
        var periods = db.rows("""
                SELECT p.id,p.starts_on,p.ends_before,
                    COALESCE(SUM(CASE WHEN o.counted THEN o.order_amount ELSE 0 END),0) AS spending,
                    COALESCE(SUM(CASE WHEN o.counted THEN o.savings_amount ELSE NULL END),0) AS savings,
                    COUNT(CASE WHEN o.counted AND o.savings_amount IS NULL THEN 1 END) AS missing_savings_count,
                    COUNT(o.id) AS order_count
                FROM crm_mall_membership_period p LEFT JOIN crm_mall_order o
                    ON o.enterprise_id=p.enterprise_id AND o.customer_id=p.customer_id AND o.period_id=p.id
                WHERE p.enterprise_id=? AND p.customer_id=?
                GROUP BY p.id,p.starts_on,p.ends_before ORDER BY p.starts_on DESC
                """, actor.enterpriseId(), id).stream().map(period -> {
            LocalDate start = LocalDate.parse(str(period, "starts_on")), end = LocalDate.parse(str(period, "ends_before"));
            return fields("id", str(period,"id"), "startsOn", start, "endsOn", end.minusDays(1),
                    "active", !today.isBefore(start) && today.isBefore(end), "spending", str(period,"spending"),
                    "savings", str(period,"savings"), "missingSavingsCount", number(period,"missing_savings_count"),
                    "orderCount", number(period,"order_count"));
        }).toList();
        return fields("mallUserId", str(customer,"mall_user_id"), "periods", periods);
    }

    public Map<String,Object> preview(IdentityService.Actor actor, Contracts.CrmMallOrderBatch command) {
        requireManager(actor);
        return receipt(plan(actor.enterpriseId(), command), false, null);
    }

    @Transactional
    public Map<String,Object> submit(IdentityService.Actor actor, Contracts.CrmMallOrderBatch command) {
        requireManager(actor);
        String enterprise = actor.enterpriseId();
        lock(enterprise);
        var plans = plan(enterprise, command);
        int imported = 0, backfilled = 0;
        for (var p : plans) {
            if (!p.status.equals("READY")) continue;
            if (p.backfill) {
                var order = new LinkedHashMap<>(decodeOrder(p.existingFields));
                order.put(SAVINGS_FIELD, p.savings.toPlainString());
                if (db.update("UPDATE crm_mall_order SET savings_amount=?,order_fields=? WHERE enterprise_id=? AND customer_id=? AND id=? AND savings_amount IS NULL",
                        p.savings, JSON.writeValueAsString(order), enterprise, p.customerId, p.orderId) != 1)
                    throw new BusinessException(409, "CONFLICT", "订单金额已更新，请重新导入预览。");
                p.status = "IMPORTED";
                p.message = "已补齐历史订单已省金额";
                backfilled++;
                imported++;
                continue;
            }
            p.orderId = id();
            db.update("""
                    INSERT INTO crm_mall_order(id,enterprise_id,customer_id,period_id,order_number,ordered_at,
                        order_amount,savings_amount,counted,product,order_fields,fingerprint) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)
                    """, p.orderId, enterprise, p.customerId, p.periodId, p.number(), p.orderedAt,
                    p.amount, p.savings, p.counted, p.value("商品信息"), JSON.writeValueAsString(p.orderFields()), p.fingerprint);
            p.status = "IMPORTED";
            p.message = "已归档";
            imported++;
        }
        String batchId = imported == 0 ? null : id();
        if (batchId != null) logs.record(actor, batchId, "CRM_IMPORT", "CRM", "IMPORT", "WEB",
                "归档商城订单", null, fields("importedCount", imported-backfilled, "backfilledCount", backfilled));
        return receipt(plans, true, batchId);
    }

    private List<Row> plan(String enterprise, Contracts.CrmMallOrderBatch command) {
        var rows = command.rows().stream().map(Row::new).toList();
        var customers = new HashMap<String,Optional<Map<String,Object>>>();
        var periods = new HashMap<String,List<Map<String,Object>>>();
        var numbers = new TreeSet<String>();
        for (var p : rows) if (!p.number().isEmpty() && p.number().length() <= 128) numbers.add(p.number());
        var known = new HashMap<String,Map<String,Object>>();
        if (!numbers.isEmpty()) {
            var args = new ArrayList<Object>();
            args.add(enterprise);
            args.addAll(numbers);
            for (var row : db.rows("SELECT id,order_number,customer_id,fingerprint,savings_amount,order_fields FROM crm_mall_order WHERE enterprise_id=? AND order_number IN ("
                    + Pages.placeholders(numbers) + ")", args.toArray())) known.put(str(row,"order_number"),row);
        }
        var legacyNumbers = new HashSet<String>();
        for (var c : db.rows("SELECT mall_records FROM crm_customer WHERE enterprise_id=? AND mall_records IS NOT NULL", enterprise)) {
            for (var order : JSON.readValue(str(c,"mall_records"), LEGACY_ORDERS)) {
                String number = order.get("订单编号");
                if (number != null && numbers.contains(number.strip())) legacyNumbers.add(number.strip());
            }
        }
        var byNumber = new HashMap<String,List<Row>>();
        for (var p : rows) if (!p.number().isEmpty()) byNumber.computeIfAbsent(p.number(), ignored -> new ArrayList<>()).add(p);
        var accepted = new HashMap<String,Row>();
        for (var p : rows) {
            if (!p.validate()) continue;
            var same = byNumber.get(p.number());
            if (same.stream().anyMatch(row -> !row.userId().equals(p.userId()) || !row.fingerprint.equals(p.fingerprint)
                    || !Objects.equals(row.savingsKey(), p.savingsKey()))) {
                p.reject("文件内的订单编号重复且内容冲突。"); continue;
            }
            var customer = customers.computeIfAbsent(p.userId(), userId -> db.optional(
                    "SELECT id,name FROM crm_customer WHERE enterprise_id=? AND customer_type='PERSONAL' AND mall_user_id=?", enterprise, userId));
            if (customer.isEmpty()) { p.reject("找不到对应的已有个人客户。"); continue; }
            p.customerId = str(customer.get(),"id");
            p.customerName = str(customer.get(),"name");
            var saved = known.get(p.number());
            if (saved != null) {
                if (p.customerId.equals(str(saved,"customer_id")) && p.fingerprint.equals(str(saved,"fingerprint"))) {
                    var savedSavings = (BigDecimal) saved.get("savings_amount");
                    if (p.savings != null && savedSavings == null) {
                        p.orderId = str(saved,"id");
                        if (accepted.putIfAbsent(p.number(), p) != null) { p.duplicate(); continue; }
                        p.backfill = true;
                        p.existingFields = str(saved,"order_fields");
                        p.status = "READY";
                        p.message = "可补齐历史订单已省金额，不重复记账";
                    } else if (p.savings != null && p.savings.compareTo(savedSavings) != 0) {
                        p.reject("已归档订单的本单已省金额不同，请核对订单号和数据来源。");
                    } else {
                        p.savings = savedSavings;
                        p.orderId = str(saved,"id");
                        p.duplicate();
                    }
                } else p.reject("该订单号已存在，客户或内容与原记录不一致。");
                continue;
            }
            if (legacyNumbers.contains(p.number())) {
                p.reject("历史档案已存在该订单号，请核对后处理。"); continue;
            }
            var history = periods.computeIfAbsent(p.customerId, id -> db.rows(
                    "SELECT id,starts_on,ends_before FROM crm_mall_membership_period WHERE enterprise_id=? AND customer_id=?", enterprise,id));
            var date = p.orderedAt.atZoneSameInstant(MALL_ZONE).toLocalDate();
            var matches = history.stream().filter(period -> !date.isBefore(LocalDate.parse(str(period,"starts_on")))
                    && date.isBefore(LocalDate.parse(str(period,"ends_before")))).toList();
            if (matches.size() != 1) {
                p.reject(matches.isEmpty() ? "下单日没有对应的有效会员周期。" : "会员周期重叠，请核对。"); continue;
            }
            p.periodId = str(matches.getFirst(),"id");
            p.periodStart = str(matches.getFirst(),"starts_on");
            p.periodEnd = LocalDate.parse(str(matches.getFirst(),"ends_before")).minusDays(1).toString();
            if (p.savings == null) {
                p.reject("缺少本单已省金额，请检查原始订单数据（无优惠须明确为 0）。"); continue;
            }
            if (accepted.putIfAbsent(p.number(),p) != null) { p.duplicate(); continue; }
            p.status = "READY";
            p.message = p.counted ? "可导入，计入会员周期统计" : "可归档，当前状态不计入会员周期统计";
        }
        return rows;
    }

    @Transactional
    public Map<String,Object> list(IdentityService.Actor actor, String customerId, String keyword, String cursor, int limit) {
        requireManager(actor);
        var args = new ArrayList<Object>();
        args.add(actor.enterpriseId());
        if (customerId != null) customer(actor,customerId);
        CustomerOrders.index(db,actor.enterpriseId(),customerId);
        String sql = CustomerOrders.SELECT;
        var histories = new HashMap<String,List<Map<String,String>>>();
        if (customerId != null) {
            sql += " AND o.customer_id=?";
            args.add(customerId);
        }
        String query = keyword == null ? "" : keyword.strip().toLowerCase(Locale.ROOT);
        if (!query.isBlank()) {
            if (query.length() > 128) throw BusinessException.invalid("订单搜索最多 128 字。");
            sql += " AND (LOWER(c.name) LIKE ? ESCAPE '!' OR LOWER(c.mall_user_id) LIKE ? ESCAPE '!' OR LOWER(o.order_number) LIKE ? ESCAPE '!' OR LOWER(o.product) LIKE ? ESCAPE '!')";
            String pattern = "%" + query.replace("!","!!").replace("%","!%").replace("_","!_") + "%";
            args.addAll(Collections.nCopies(4,pattern));
        }
        return Pages.sqlPage(db, sql, args, cursor, Math.clamp(limit,1,50),
                actor.enterpriseId()+":"+actor.id()+":mall-orders:"+customerId+":"+query, List.of("sort_at","id"), true,
                row -> fields("id", str(row,"id"), "customerId", str(row,"customer_id"),
                        "customerName",str(row,"customer_name"), "mallUserId",str(row,"mall_user_id"),
                        "orderedAt", str(row,"ordered_at"), "counted", row.get("counted"),
                        "orderRecord", CustomerOrders.project(row,row.get("order_fields") != null ? List.of() :
                                histories.computeIfAbsent(str(row,"customer_id"), id -> CustomerOrders.history(customer(actor,id))),
                                CustomerFieldGrants.ORDER)));
    }

    static OffsetDateTime orderTime(String text) {
        if (text.isBlank()) return null;
        String iso = text.replace(' ', 'T');
        try { return OffsetDateTime.parse(iso); } catch (DateTimeException ignored) {}
        try { return LocalDateTime.parse(iso).atZone(MALL_ZONE).toOffsetDateTime(); } catch (DateTimeException ignored) {}
        try { return LocalDate.parse(iso).atStartOfDay(MALL_ZONE).toOffsetDateTime(); } catch (DateTimeException ignored) { return null; }
    }

    static Map<String,String> decodeOrder(String json) {
        return JSON.readValue(json, ORDER_FIELDS);
    }

    private static Map<String,Object> receipt(List<Row> rows, boolean submitted, String batchId) {
        return fields("submitted",submitted, "batchId",batchId, "rows",rows.stream().map(Row::view).toList(),
                "ready",count(rows,"READY"), "imported",count(rows,"IMPORTED"), "duplicates",count(rows,"DUPLICATE"), "errors",count(rows,"ERROR"));
    }

    private static long count(List<Row> rows,String status) {
        return rows.stream().filter(row -> status.equals(row.status)).count();
    }

    private static final class Row {
        final int rowNumber;
        final Map<String,String> values = new LinkedHashMap<>();
        final String fingerprint;
        final String savingsText;
        String customerId, customerName, periodId, periodStart, periodEnd, orderId, status, message;
        OffsetDateTime orderedAt;
        BigDecimal amount, savings;
        boolean counted, backfill;
        String existingFields;

        Row(Contracts.CrmMallOrderRow row) {
            rowNumber = row.rowNumber();
            savingsText = Objects.toString(row.savings(), "").strip();
            for (String key : CustomerFieldGrants.MALL)
                values.put(key, Objects.toString(row.values().get(key),"").strip());
            fingerprint = IdentityService.hash(JSON.writeValueAsString(IDENTITY_FIELDS.stream().map(this::value).toList()));
        }

        String savingsKey() {
            return AMOUNT.matcher(savingsText).matches()
                    ? new BigDecimal(savingsText).setScale(2).toPlainString() : savingsText;
        }

        Map<String,String> orderFields() {
            var fields = new LinkedHashMap<>(values);
            if (savings != null) fields.put(SAVINGS_FIELD, savings.toPlainString());
            return fields;
        }

        String value(String key) { return values.get(key); }
        String number() { return value("订单编号"); }
        String userId() { return value("用户名称"); }
        void reject(String reason) { status = "ERROR"; message = reason; }
        void duplicate() { status = "DUPLICATE"; message = "相同订单，跳过"; }

        boolean validate() {
            if (values.values().stream().anyMatch(value -> value.length()>2000)) { reject("单元格内容超过 2000 字。"); return false; }
            if (!USER_ID.matcher(userId()).matches()) { reject("用户名称须为有效的 cus 客户 ID。"); return false; }
            if (number().isBlank() || number().length()>128) { reject("订单编号缺失或过长。"); return false; }
            orderedAt = orderTime(value("下单时间"));
            if (orderedAt == null || orderedAt.isAfter(OffsetDateTime.now().plusMinutes(5))) {
                reject("下单时间缺失、无效或在未来。"); return false;
            }
            if (!AMOUNT.matcher(value("订单金额")).matches()) { reject("订单金额须为非负数字，最多两位小数。"); return false; }
            amount = new BigDecimal(value("订单金额"));
            if (!savingsText.isEmpty()) {
                if (!AMOUNT.matcher(savingsText).matches()) {
                    reject("本单已省金额须为非负数字，最多两位小数。");
                    return false;
                }
                savings = new BigDecimal(savingsText).setScale(2);
            }
            counted = PAID.contains(value("支付状态")) && COUNTABLE_ORDER_STATUS.contains(value("订单状态"));
            return true;
        }

        Map<String,Object> view() {
            return fields("rowNumber", rowNumber, "mallUserId", userId(), "memberName", value("会员备注"), "orderNumber",number(),
                    "product",value("商品信息"), "orderedAt",value("下单时间"), "amount",value("订单金额"),
                    "savings", savings == null ? null : savings.toPlainString(), "counted",counted,
                    "customerId",customerId,"customerName",customerName,"periodStart",periodStart,"periodEnd",periodEnd,
                    "orderId",orderId, "status",status,"message",message);
        }
    }
}
