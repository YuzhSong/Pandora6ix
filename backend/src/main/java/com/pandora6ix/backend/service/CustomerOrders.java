package com.pandora6ix.backend.service;

import com.pandora6ix.backend.api.BusinessException;
import com.pandora6ix.backend.repository.BusinessDb;
import java.util.*;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import static com.pandora6ix.backend.repository.BusinessDb.*;

/** Read model only. Embedded records retain their original array positions. */
final class CustomerOrders {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TypeReference<List<Map<String,String>>> HISTORY = new TypeReference<>() {};

    // Both branches are scoped by the caller. Never use the order number as a cross-customer join.
    static final String SOURCE = """
            (SELECT id, enterprise_id, customer_id, CONCAT('mall-',id) record_id,
                    ordered_at, created_at, product, order_number, counted, order_fields
             FROM crm_mall_order
             UNION ALL
             SELECT CONCAT('legacy-',r.id), r.enterprise_id, r.customer_id, r.record_id,
                    r.occurred_at, r.created_at, r.title, r.order_number, FALSE, NULL
             FROM crm_customer_order_index r
             WHERE NOT EXISTS (SELECT 1 FROM crm_mall_order m
                 WHERE m.enterprise_id=r.enterprise_id AND m.customer_id=r.customer_id
                   AND m.order_number=TRIM(r.order_number))) o
            """;
    static final String SELECT = "SELECT o.*,COALESCE(o.ordered_at,o.created_at) sort_at,c.name customer_name,c.mall_user_id FROM " + SOURCE
            + " JOIN crm_customer c ON c.enterprise_id=o.enterprise_id AND c.id=o.customer_id WHERE o.enterprise_id=?";

    static List<Map<String,String>> history(Map<String,Object> customer) {
        String raw = str(customer,"mall_records");
        return raw == null ? List.of() : JSON.readValue(raw,HISTORY);
    }

    // Called inside the enclosing transaction. Negative markers distinguish the new index
    // (including orders without a number or product) from the original V28 index.
    static void index(BusinessDb db, String tenant, String customerId) {
        String sql = """
                SELECT c.id FROM crm_customer c WHERE c.enterprise_id=? AND c.mall_records IS NOT NULL
                AND NOT EXISTS (SELECT 1 FROM crm_customer_index_version v WHERE v.enterprise_id=c.enterprise_id
                  AND v.customer_id=c.id AND v.version=-1-c.version)
                """;
        var pending = customerId == null ? db.rows(sql+" ORDER BY c.id",tenant)
                : db.rows(sql+" AND c.id=?",tenant,customerId);
        for (var entry : pending) {
            String id = str(entry,"id");
            var customer = db.lock("crm_customer",tenant,id);
            long marker = -1 - number(customer,"version");
            if (db.optional("SELECT customer_id FROM crm_customer_index_version WHERE enterprise_id=? AND customer_id=? AND version=?",
                    tenant,id,marker).isPresent()) continue;
            db.update("DELETE FROM crm_customer_order_index WHERE enterprise_id=? AND customer_id=?",tenant,id);
            var records = history(customer);
            for (int i=0; i<records.size(); i++) {
                var row = records.get(i);
                if (CustomerFieldGrants.ORDER.stream().noneMatch(k -> !Objects.toString(row.get(k),"").isBlank())) continue;
                db.update("""
                        INSERT INTO crm_customer_order_index
                        (id,enterprise_id,customer_id,record_id,occurred_at,title,order_number,created_at)
                        VALUES(?,?,?,?,?,?,?,?)
                        """,id+":"+i,tenant,id,String.valueOf(i),CrmMallOrders.orderTime(Objects.toString(row.get("下单时间"),"").strip()),
                        row.get("商品信息"),row.get("订单编号"),customer.get("created_at"));
            }
            db.update("MERGE INTO crm_customer_index_version(enterprise_id,customer_id,version) KEY(enterprise_id,customer_id) VALUES(?,?,?)",
                    tenant,id,marker);
        }
    }

    static Set<String> allowed(boolean full, Collection<String> grants) {
        if (full) return CustomerFieldGrants.ORDER;
        var keys = new TreeSet<String>();
        for (var key : CustomerFieldGrants.ORDER) if (grants.contains("mall:"+key)) keys.add(key);
        return keys;
    }

    static Map<String,String> project(Map<String,Object> row, List<Map<String,String>> history, Set<String> keys) {
        String raw = str(row,"order_fields");
        Map<String,String> values;
        if (raw != null) values = CrmMallOrders.decodeOrder(raw);
        else {
            int index = Integer.parseInt(str(row,"record_id"));
            if (index < 0 || index >= history.size()) throw BusinessException.missing();
            values = history.get(index);
        }
        var visible = new LinkedHashMap<String,String>();
        values.forEach((key,value) -> {
            if (keys.contains(key) && value != null && !value.isBlank()) visible.put(key,value);
        });
        return visible;
    }

    static List<Map<String,String>> records(BusinessDb db, String tenant, String id,
            List<Map<String,String>> history, Set<String> keys) {
        if (keys.isEmpty()) return List.of();
        index(db,tenant,id);
        return db.rows(SELECT+" AND o.customer_id=? ORDER BY o.ordered_at DESC NULLS LAST,o.id DESC",tenant,id)
                .stream().map(row -> project(row,history,keys)).filter(record -> !record.isEmpty()).toList();
    }
}
