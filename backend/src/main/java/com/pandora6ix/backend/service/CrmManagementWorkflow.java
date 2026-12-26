package com.pandora6ix.backend.service;

import com.pandora6ix.backend.api.*;
import com.pandora6ix.backend.repository.BusinessDb;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;
import static com.pandora6ix.backend.repository.BusinessDb.*;

@Service
public class CrmManagementWorkflow {
    private final BusinessDb db;
    private final CustomerRecordAccess access;
    private final OperationLogService logs;
    private final tools.jackson.databind.json.JsonMapper json;
    public CrmManagementWorkflow(BusinessDb db,CustomerRecordAccess access,OperationLogService logs,tools.jackson.databind.json.JsonMapper json){this.db=db;this.access=access;this.logs=logs;this.json=json;}
    private static void manager(IdentityService.Actor a){if(!CustomerRecordAccess.full(a))throw BusinessException.forbidden();}
    private String scope(IdentityService.Actor a,String value){return a.enterpriseId()+":"+a.id()+":crm-flow:"+value;}
    @Transactional
    public Map<String,Object> plans(IdentityService.Actor a,String c,String cursor,int limit){
        access.require(a,c,"followups",false);legacyPlans(a,c);
        String sql="SELECT p.* FROM crm_customer_contact_plan p WHERE p.enterprise_id=? AND p.customer_id=?";
        var args=new ArrayList<Object>(List.of(a.enterpriseId(),c));
        if(!CustomerRecordAccess.full(a)){sql+=" AND p.executor_user_id=?";args.add(a.id());}
        return Pages.sqlPage(db,sql,args,cursor,limit,scope(a,"plans:"+c),List.of("due_at","id"),false,CrmManagementWorkflow::plan);
    }
    @Transactional
    public Map<String,Object> myPlans(IdentityService.Actor a,String cursor,int limit){
        access.requireExecutor(a);legacyPlans(a,null);
        return Pages.sqlPage(db,"SELECT p.*,c.name customer_name FROM crm_customer_contact_plan p JOIN crm_customer c ON c.id=p.customer_id AND c.enterprise_id=p.enterprise_id WHERE p.enterprise_id=? AND p.executor_user_id=? AND c.owner_user_id=? AND p.status='PENDING' AND CONCAT(',',c.granted_fields,',') LIKE '%,records:followups,%'",List.of(a.enterpriseId(),a.id(),a.id()),cursor,limit,scope(a,"my-plans"),List.of("due_at","id"),false,CrmManagementWorkflow::plan);
    }
    @Transactional
    public Object nextContact(IdentityService.Actor a,String c){
        access.require(a,c,"followups",false);legacyPlans(a,c);
        String sql="SELECT due_at FROM crm_customer_contact_plan WHERE enterprise_id=? AND customer_id=? AND status='PENDING'";
        var args=new ArrayList<Object>(List.of(a.enterpriseId(),c));
        if(!CustomerRecordAccess.full(a)){sql+=" AND executor_user_id=?";args.add(a.id());}
        return db.optional(sql+" ORDER BY due_at,id LIMIT 1",args.toArray()).map(r->str(r,"due_at")).orElse(null);
    }
    @Transactional
    public void prepareLegacy(IdentityService.Actor actor){manager(actor);legacyPlans(actor,null);}
    private void legacyPlans(IdentityService.Actor a,String c){
        String sql="SELECT f.* FROM crm_customer_followup f JOIN crm_customer c ON c.id=f.customer_id AND c.enterprise_id=f.enterprise_id WHERE f.enterprise_id=? AND f.next_contact_at IS NOT NULL AND NOT EXISTS(SELECT 1 FROM crm_customer_contact_plan p WHERE p.enterprise_id=f.enterprise_id AND p.source_followup_id=f.id)";
        var args=new ArrayList<Object>(List.of(a.enterpriseId()));if(c!=null){sql+=" AND f.customer_id=?";args.add(c);}if(!CustomerRecordAccess.full(a)){sql+=" AND c.owner_user_id=? AND f.executor_user_id=?";args.add(a.id());args.add(a.id());}
        for(var r:db.rows(sql,args.toArray())){
            db.lock("crm_customer",a.enterpriseId(),str(r,"customer_id"));
            if(db.optional("SELECT id FROM crm_customer_contact_plan WHERE enterprise_id=? AND source_followup_id=?",a.enterpriseId(),str(r,"id")).isPresent())continue;
            db.update("INSERT INTO crm_customer_contact_plan(id,enterprise_id,customer_id,due_at,instruction,executor_user_id,executor_name,source_followup_id,recorder_user_id,created_at) VALUES(?,?,?,?,?,?,?,?,?,?)",str(r,"id"),a.enterpriseId(),str(r,"customer_id"),r.get("next_contact_at"),"后续联系："+str(r,"content").substring(0,Math.min(1900,str(r,"content").length())),str(r,"executor_user_id"),str(r,"executor_name"),str(r,"id"),str(r,"recorder_user_id"),r.get("created_at"));
        }
    }
    private Map<String,Object> executor(IdentityService.Actor a,Map<String,Object> customer,String user){
        if(!user.equals(str(customer,"owner_user_id")))throw BusinessException.invalid("请先将客户资料授权给该员工，再安排联系。");
        if(!access.allowed(new IdentityService.Actor(user,a.enterpriseId(),null,Set.of("EMPLOYEE"),"plan"),customer,"records:followups"))throw BusinessException.invalid("请先授权员工查看及记录客户跟进。");
        return db.one("SELECT id,display_name FROM app_user WHERE enterprise_id=? AND id=? AND status='ACTIVE' AND employment_status='IN_SERVICE' AND NOT EXISTS(SELECT 1 FROM user_role ur WHERE ur.user_id=app_user.id AND ur.enterprise_id=app_user.enterprise_id AND ur.role_code IN ('ADMIN','FOUNDER'))",a.enterpriseId(),user);
    }
    @Transactional
    public Map<String,Object> createPlan(IdentityService.Actor a,String c,Contracts.CrmContactPlanCreate command){
        manager(a);var customer=access.customer(a,c,true);var user=executor(a,customer,command.executorUserId());
        String id=command.requestId()==null?id():command.requestId();
        var prior=db.optional("SELECT * FROM crm_customer_contact_plan WHERE id=?",id);
        if(prior.isPresent()){
            var saved=prior.get();
            if(!a.enterpriseId().equals(str(saved,"enterprise_id"))||!c.equals(str(saved,"customer_id"))||!a.id().equals(str(saved,"recorder_user_id"))||!command.executorUserId().equals(str(saved,"executor_user_id"))||!command.instruction().strip().equals(str(saved,"instruction"))||!command.dueAt().toInstant().equals(((OffsetDateTime)saved.get("due_at")).toInstant()))throw new BusinessException(409,"CONFLICT","该提交编号已使用，请刷新核对安排。");
            return plan(saved);
        }
        db.update("INSERT INTO crm_customer_contact_plan(id,enterprise_id,customer_id,due_at,instruction,executor_user_id,executor_name,recorder_user_id) VALUES(?,?,?,?,?,?,?,?)",id,a.enterpriseId(),c,command.dueAt(),command.instruction().strip(),command.executorUserId(),str(user,"display_name"),a.id());
        logs.record(a,id,"CRM_CONTACT_PLAN","CRM","CREATE","WEB","安排客户联系",null,fields("customerId",c,"executorUserId",command.executorUserId(),"dueAt",command.dueAt()));return plan(db.entity("crm_customer_contact_plan",a.enterpriseId(),id));
    }
    @Transactional
    public Map<String,Object> editPlan(IdentityService.Actor a,String c,String id,Contracts.CrmContactPlanEdit command){
        manager(a);var customer=access.customer(a,c,true);var user=executor(a,customer,command.executorUserId());
        var before=db.one("SELECT * FROM crm_customer_contact_plan WHERE enterprise_id=? AND customer_id=? AND id=? FOR UPDATE",a.enterpriseId(),c,id);if(!"PENDING".equals(str(before,"status")))throw new BusinessException(409,"CONFLICT","仅可调整待处理的联系安排。");
        BusinessException.checkVersion(db.update("UPDATE crm_customer_contact_plan SET due_at=?,instruction=?,executor_user_id=?,executor_name=?,version=version+1,updated_at=CURRENT_TIMESTAMP WHERE enterprise_id=? AND id=? AND version=?",command.dueAt(),command.instruction().strip(),command.executorUserId(),str(user,"display_name"),a.enterpriseId(),id,command.expectedVersion()));
        logs.record(a,id,"CRM_CONTACT_PLAN","CRM","UPDATE","WEB","调整客户联系安排",fields("version",number(before,"version")),fields("version",command.expectedVersion()+1));return plan(db.entity("crm_customer_contact_plan",a.enterpriseId(),id));
    }
    @Transactional
    public Map<String,Object> cancelPlan(IdentityService.Actor a,String c,String id,Contracts.CrmContactPlanCancel command){
        manager(a);access.customer(a,c,true);var before=db.one("SELECT * FROM crm_customer_contact_plan WHERE enterprise_id=? AND customer_id=? AND id=? FOR UPDATE",a.enterpriseId(),c,id);
        if(!"PENDING".equals(str(before,"status")))throw new BusinessException(409,"CONFLICT","仅可取消待处理安排。");
        BusinessException.checkVersion(db.update("UPDATE crm_customer_contact_plan SET status='CANCELLED',version=version+1,updated_at=CURRENT_TIMESTAMP WHERE enterprise_id=? AND id=? AND version=?",a.enterpriseId(),id,command.expectedVersion()));
        logs.record(a,id,"CRM_CONTACT_PLAN","CRM","UPDATE","WEB","取消客户联系安排",fields("status","PENDING"),fields("status","CANCELLED"));return plan(db.entity("crm_customer_contact_plan",a.enterpriseId(),id));
    }
    public void completePlan(IdentityService.Actor a,String c,String id,String followup){
        if(id==null||id.isBlank())return;access.requireExecutor(a);access.require(a,c,"followups",true);
        var before=db.one("SELECT * FROM crm_customer_contact_plan WHERE enterprise_id=? AND customer_id=? AND id=? FOR UPDATE",a.enterpriseId(),c,id);
        if(!a.id().equals(str(before,"executor_user_id")))throw BusinessException.forbidden();
        if(!"PENDING".equals(str(before,"status")))throw new BusinessException(409,"CONFLICT","该联系安排已处理，请刷新核对。");
        db.update("UPDATE crm_customer_contact_plan SET status='COMPLETED',completed_followup_id=?,version=version+1,updated_at=CURRENT_TIMESTAMP WHERE enterprise_id=? AND id=?",followup,a.enterpriseId(),id);
        logs.record(a,id,"CRM_CONTACT_PLAN","CRM","UPDATE","ANDROID","员工完成客户联系",fields("status","PENDING"),fields("status","COMPLETED","followupId",followup));
    }
    @Transactional
    public Map<String,Object> enableEntitlement(IdentityService.Actor a,String c,String id,Contracts.CrmEntitlementEnabled command){
        manager(a);access.customer(a,c,true);db.one("SELECT id FROM crm_customer_entitlement WHERE enterprise_id=? AND customer_id=? AND id=?",a.enterpriseId(),c,id);
        BusinessException.checkVersion(db.update("UPDATE crm_customer_entitlement SET enabled=?,version=version+1 WHERE enterprise_id=? AND id=? AND version=?",command.enabled(),a.enterpriseId(),id,command.expectedVersion()));
        logs.record(a,id,"CRM_ENTITLEMENT","CRM","UPDATE","WEB","调整权益可用状态",null,fields("enabled",command.enabled()));return fields("id",id,"enabled",command.enabled(),"version",command.expectedVersion()+1);
    }
    private static Map<String,Object> plan(Map<String,Object> row){var result=BusinessDb.view(row);var due=(OffsetDateTime)row.get("due_at");result.put("overdue","PENDING".equals(str(row,"status"))&&due.isBefore(OffsetDateTime.now()));return result;}
}
