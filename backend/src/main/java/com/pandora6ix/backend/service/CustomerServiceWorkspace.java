package com.pandora6ix.backend.service;

import com.pandora6ix.backend.api.*;
import com.pandora6ix.backend.repository.BusinessDb;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;
import static com.pandora6ix.backend.repository.BusinessDb.*;

@Service
public class CustomerServiceWorkspace {
    private final BusinessDb db;
    private final CustomerRecordAccess access;
    private final OperationLogService logs;
    private final CrmManagementWorkflow workflow;
    private final tools.jackson.databind.json.JsonMapper json;
    public CustomerServiceWorkspace(BusinessDb db, CustomerRecordAccess access, OperationLogService logs, tools.jackson.databind.json.JsonMapper json,CrmManagementWorkflow workflow) {
        this.db=db; this.access=access; this.logs=logs; this.json=json;this.workflow=workflow;
    }
    @Transactional
    public Map<String,Object> context(IdentityService.Actor actor,String customerId) {
        var customer=access.customer(actor,customerId,false);
        var collections=List.of("followups","activities","entitlements").stream().filter(c->access.allowed(actor,customer,"records:"+c)).toList();
        Object next=null;
        if(collections.contains("followups"))next=workflow.nextContact(actor,customerId);
        var people=CustomerRecordAccess.full(actor) ? db.rows("SELECT id,display_name,login_name FROM app_user WHERE enterprise_id=? AND status='ACTIVE' AND employment_status='IN_SERVICE' AND NOT EXISTS(SELECT 1 FROM user_role ur WHERE ur.enterprise_id=app_user.enterprise_id AND ur.user_id=app_user.id AND ur.role_code IN ('ADMIN','FOUNDER')) ORDER BY display_name,id",actor.enterpriseId()).stream().map(r->fields("id",str(r,"id"),"displayName",str(r,"display_name"),"loginName",str(r,"login_name"))).toList() : List.of();
        return fields("canManage",CustomerRecordAccess.full(actor),"canAssignCustomer",actor.has("FOUNDER"),"collections",collections,"executorUserId",str(customer,"owner_user_id"),"people",people,"nextContactAt",next);
    }
    public Map<String,Object> followups(IdentityService.Actor actor,String customerId,String cursor,int limit,String keyword) {
        access.require(actor,customerId,"followups",false);
        String term = keyword == null ? "" : keyword.strip().toLowerCase(Locale.ROOT);
        if (term.isEmpty()) return page(actor,customerId,"crm_customer_followup",cursor,limit);
        if (term.length()>128) throw BusinessException.invalid("跟进搜索最多 128 字。");
        return Pages.sqlPage(db,namedQuery("crm_customer_followup")+
                " AND (LOWER(r.content) LIKE ? ESCAPE '!' OR LOWER(r.method) LIKE ? ESCAPE '!')",
                List.of(actor.enterpriseId(),customerId,Pages.like(term),Pages.like(term)),cursor,limit,
                scope(actor,customerId,"followups:"+term),List.of("occurred_at","id"),true,CustomerServiceWorkspace::record);
    }
    public Map<String,Object> detail(IdentityService.Actor a,String c,String type,String id) {
        if(type.equals("ORDER")) {
            var customer=access.customer(a,c,false);String raw=str(customer,"mall_records");
            if (id.startsWith("mall-") && CustomerRecordAccess.full(a)) {
                var order = db.one("SELECT order_fields,created_at FROM crm_mall_order WHERE enterprise_id=? AND customer_id=? AND id=?",
                        a.enterpriseId(),c,id.substring(5));
                return fields("id",id,"customerId",c,"createdAt",str(order,"created_at"),"orderRecord",CrmMallOrders.decodeOrder(str(order,"order_fields")));
            }
            int index;try{index=Integer.parseInt(id);}catch(NumberFormatException error){throw BusinessException.missing();}
            @SuppressWarnings("unchecked") List<Map<String,String>> orders=raw==null?List.of():json.readValue(raw,List.class);
            if(index<0||index>=orders.size())throw BusinessException.missing();
            var record=new LinkedHashMap<String,String>();
            orders.get(index).forEach((key,value)->{if(access.allowed(a,customer,"mall:"+key))record.put(key,value);});
            if(record.isEmpty())throw BusinessException.missing();
            return fields("id",id,"customerId",c,"createdAt",str(customer,"created_at"),"orderRecord",record);
        }
        if(type.equals("PLAN")||type.equals("ENTITLEMENT")){
            access.require(a,c,type.equals("PLAN")?"followups":"entitlements",false);
            var row=db.one("SELECT * FROM "+(type.equals("PLAN")?"crm_customer_contact_plan":"crm_customer_entitlement")+" WHERE enterprise_id=? AND customer_id=? AND id=?",a.enterpriseId(),c,id);
            if(type.equals("PLAN")&&!CustomerRecordAccess.full(a)&&!a.id().equals(str(row,"executor_user_id")))throw BusinessException.missing();
            return BusinessDb.view(row);
        }
        String table=switch(type){case "FOLLOWUP"->"crm_customer_followup";case "ACTIVITY"->"crm_customer_activity";case "SERVICE"->"crm_customer_service_use";default->throw BusinessException.invalid("记录类型无效。");};
        access.require(a,c,type.equals("FOLLOWUP")?"followups":type.equals("ACTIVITY")?"activities":"entitlements",false);
        return record(db.one(namedQuery(table)+" AND r.id=?",a.enterpriseId(),c,id));
    }
    public Map<String,Object> uses(IdentityService.Actor actor,String customerId,String entitlementId,String cursor,int limit) {
        access.require(actor,customerId,"entitlements",false); entitlement(actor,customerId,entitlementId);
        return Pages.sqlPage(db,namedQuery("crm_customer_service_use")+" AND r.entitlement_id=?",List.of(actor.enterpriseId(),customerId,entitlementId),cursor,limit,scope(actor,customerId,"uses:"+entitlementId),List.of("occurred_at","id"),true,CustomerServiceWorkspace::record);
    }
    @Transactional
    public Map<String,Object> followup(IdentityService.Actor actor,String customerId,Contracts.CrmFollowupCreate c) {
        access.requireExecutor(actor);
        access.require(actor,customerId,"followups",true);
        validateTimes(c.occurredAt(),c.nextContactAt());
        if(c.activityId()!=null && !c.activityId().isBlank()) {
            access.require(actor,customerId,"activities",false);
            db.one("SELECT id FROM crm_customer_activity WHERE enterprise_id=? AND customer_id=? AND id=?",actor.enterpriseId(),customerId,c.activityId());
        }
        var executor=access.executor(actor,c.executorUserId());
        String fingerprint=IdentityService.hash(json.writeValueAsString(c));
        var prior=prior(actor,customerId,"crm_customer_followup",c.requestId(),fingerprint);
        if(prior!=null) return prior;
        String id=id();
        db.update("INSERT INTO crm_customer_followup(id,enterprise_id,customer_id,request_id,fingerprint,occurred_at,method,content,feedback,outcome,next_contact_at,activity_id,executor_user_id,executor_name,recorder_user_id) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",id,actor.enterpriseId(),customerId,c.requestId(),fingerprint,c.occurredAt(),c.method(),c.content().strip(),c.feedback(),c.outcome(),c.nextContactAt(),c.activityId(),str(executor,"id"),str(executor,"display_name"),actor.id());
        workflow.completePlan(actor,customerId,c.contactPlanId(),id);
        logs.record(actor,id,"CRM_ACTIVITY","CRM","CREATE","ANDROID","记录客户跟进",null,fields("customerId",customerId));
        return record(db.one(namedQuery("crm_customer_followup")+" AND r.id=?",actor.enterpriseId(),customerId,id));
    }
    @Transactional
    public Map<String,Object> use(IdentityService.Actor actor,String customerId,String entitlementId,Contracts.CrmServiceUseCreate c) {
        access.requireExecutor(actor);
        access.require(actor,customerId,"entitlements",true);
        var definition=entitlement(actor,customerId,entitlementId);
        validateTimes(c.occurredAt(),null);
        var executor=access.executor(actor,c.executorUserId());
        String fingerprint=IdentityService.hash(entitlementId+json.writeValueAsString(c));
        var prior=prior(actor,customerId,"crm_customer_service_use",c.requestId(),fingerprint);
        if(prior!=null)return prior;
        if(Boolean.FALSE.equals(definition.get("enabled")))throw BusinessException.invalid("该权益当前已停用。");
        String id=id();
        db.update("INSERT INTO crm_customer_service_use(id,enterprise_id,customer_id,entitlement_id,request_id,fingerprint,occurred_at,result,note,executor_user_id,executor_name,recorder_user_id) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",id,actor.enterpriseId(),customerId,entitlementId,c.requestId(),fingerprint,c.occurredAt(),c.result(),c.note(),str(executor,"id"),str(executor,"display_name"),actor.id());
        logs.record(actor,id,"CRM_ENTITLEMENT","CRM","CREATE","ANDROID","登记逐次服务",null,fields("customerId",customerId,"entitlementId",entitlementId));
        return record(db.one(namedQuery("crm_customer_service_use")+" AND r.id=?",actor.enterpriseId(),customerId,id));
    }
    private Map<String,Object> entitlement(IdentityService.Actor a,String c,String id) {return db.one("SELECT id,enabled FROM crm_customer_entitlement WHERE enterprise_id=? AND customer_id=? AND id=?",a.enterpriseId(),c,id);}
    private Map<String,Object> prior(IdentityService.Actor a,String c,String table,String request,String fingerprint) {
        var prior=db.optional(namedQuery(table)+" AND r.request_id=?",a.enterpriseId(),c,request);
        if(prior.isEmpty())return null;
        if(!a.id().equals(str(prior.get(),"recorder_user_id")) || !fingerprint.equals(str(prior.get(),"fingerprint"))) throw new BusinessException(409,"CONFLICT","本次提交编号已经用于其他内容，请重新核对。");
        return record(prior.get());
    }
    private static void validateTimes(OffsetDateTime occurred,OffsetDateTime next) {
        if(occurred.isAfter(OffsetDateTime.now().plusMinutes(5)))throw BusinessException.invalid("实际发生时间不能在未来。");
        if(next!=null && !next.isAfter(occurred))throw BusinessException.invalid("下次联系时间须晚于本次跟进。");
    }
    private Map<String,Object> page(IdentityService.Actor a,String c,String table,String cursor,int limit) {
        return Pages.sqlPage(db,namedQuery(table),List.of(a.enterpriseId(),c),cursor,limit,scope(a,c,table),List.of("occurred_at","id"),true,CustomerServiceWorkspace::record);
    }
    private static String namedQuery(String table) { return "SELECT r.*,u.display_name recorder_name FROM "+table+" r LEFT JOIN app_user u ON u.enterprise_id=r.enterprise_id AND u.id=r.recorder_user_id WHERE r.enterprise_id=? AND r.customer_id=?"; }
    private static String scope(IdentityService.Actor a,String c,String type){return a.enterpriseId()+":"+a.id()+":service:"+c+":"+type;}
    private static Map<String,Object> record(Map<String,Object> row) {
        var result=BusinessDb.view(row);result.remove("fingerprint");result.remove("requestId");return result;
    }
    public Map<String,Object> timeline(IdentityService.Actor a,String c,String type,String cursor,int limit) {
        var customer=access.customer(a,c,false);
        String filter=type==null?"":type;
        if(!Set.of("","FOLLOWUP","ACTIVITY","SERVICE","ORDER","ORDER_FOLLOWUP").contains(filter))throw BusinessException.invalid("时间轴类型无效。");
        var parts=new ArrayList<String>(); var args=new ArrayList<Object>();
        if(access.allowed(a,customer,"records:followups") && (filter.isEmpty()||filter.equals("FOLLOWUP")||filter.equals("ORDER_FOLLOWUP"))) add(parts,args,"SELECT CONCAT('F:',id) id,'FOLLOWUP' record_type,id record_id,occurred_at event_at,created_at,content title,outcome note,executor_name FROM crm_customer_followup WHERE enterprise_id=? AND customer_id=?",a,c);
        if(access.allowed(a,customer,"records:activities") && (filter.isEmpty()||filter.equals("ACTIVITY"))) add(parts,args,"SELECT CONCAT('A:',id) id,'ACTIVITY' record_type,id record_id,CAST(CONCAT(occurred_on,' 00:00:00+08:00') AS TIMESTAMP WITH TIME ZONE) event_at,created_at,title,note,executor_name FROM crm_customer_activity WHERE enterprise_id=? AND customer_id=?",a,c);
        if(access.allowed(a,customer,"records:entitlements") && (filter.isEmpty()||filter.equals("SERVICE"))) add(parts,args,"SELECT CONCAT('S:',s.id) id,'SERVICE' record_type,s.id record_id,s.occurred_at event_at,s.created_at,e.title,s.note,s.executor_name FROM crm_customer_service_use s JOIN crm_customer_entitlement e ON e.id=s.entitlement_id AND e.enterprise_id=s.enterprise_id AND e.customer_id=s.customer_id WHERE s.enterprise_id=? AND s.customer_id=?",a,c);
        if(access.allowed(a,customer,"mall:下单时间") && (filter.isEmpty()||filter.equals("ORDER")||filter.equals("ORDER_FOLLOWUP"))) {
            if (CustomerRecordAccess.full(a)) add(parts,args,"""
                SELECT CONCAT('M:',id) id,'ORDER' record_type,CONCAT('mall-',id) record_id,
                       ordered_at event_at,created_at,COALESCE(NULLIF(product,''),'商城订单') title,
                       order_number note,CAST(NULL AS VARCHAR) executor_name
                FROM crm_mall_order WHERE enterprise_id=? AND customer_id=?
                """,a,c);
            String raw=str(customer,"mall_records");
            if(raw!=null) {
                @SuppressWarnings("unchecked") List<Map<String,String>> orders=json.readValue(raw,List.class);
                for(int i=0;i<orders.size();i++) {
                    var order=orders.get(i); var time=orderTime(order.get("下单时间")); if(time==null)continue;
                    parts.add("SELECT CAST(? AS VARCHAR) id,'ORDER' record_type,CAST(? AS VARCHAR) record_id,CAST(? AS TIMESTAMP WITH TIME ZONE) event_at,CAST(? AS TIMESTAMP WITH TIME ZONE) created_at,CAST(? AS VARCHAR) title,CAST(? AS VARCHAR) note,CAST(NULL AS VARCHAR) executor_name");
                    args.add("O:"+i);args.add(String.valueOf(i));args.add(time);args.add(customer.get("created_at"));args.add(access.allowed(a,customer,"mall:商品信息")?order.getOrDefault("商品信息","商城订单"):"商城订单");args.add(access.allowed(a,customer,"mall:订单编号")?order.get("订单编号"):null);
                }
            }
        }
        if(parts.isEmpty())return fields("items",List.of(),"nextCursor",null);
        String grants=Optional.ofNullable(str(customer,"granted_fields")).orElse("");
        return Pages.sqlPage(db,String.join(" UNION ALL ",parts),args,cursor,limit,scope(a,c,"timeline:"+filter+":"+grants),List.of("event_at","id"),true,r->fields("id",str(r,"id"),"type",str(r,"record_type"),"recordId",str(r,"record_id"),"occurredAt",str(r,"event_at"),"createdAt",str(r,"created_at"),"title",str(r,"title"),"note",str(r,"note"),"executorName",str(r,"executor_name")));
    }
    private static void add(List<String> parts,List<Object> args,String sql,IdentityService.Actor a,String c){parts.add(sql);args.add(a.enterpriseId());args.add(c);}
    private static OffsetDateTime orderTime(String value) {
        if(value==null||value.isBlank())return null;
        try {return OffsetDateTime.parse(value);}catch(Exception ignored){}
        try {return LocalDateTime.parse(value.strip().replace(' ','T')).atZone(ZoneId.of("Asia/Shanghai")).toOffsetDateTime();}catch(Exception ignored){}
        try {return LocalDate.parse(value).atStartOfDay(ZoneId.of("Asia/Shanghai")).toOffsetDateTime();}catch(Exception ignored){return null;}
    }
}
