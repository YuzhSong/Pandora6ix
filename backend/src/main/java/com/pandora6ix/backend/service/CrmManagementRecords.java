package com.pandora6ix.backend.service;
import com.pandora6ix.backend.api.BusinessException;
import com.pandora6ix.backend.repository.BusinessDb;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;
import static com.pandora6ix.backend.repository.BusinessDb.*;

@Service
public class CrmManagementRecords {
 private final BusinessDb db;private final tools.jackson.databind.json.JsonMapper json;private final CrmManagementWorkflow workflow;
 public CrmManagementRecords(BusinessDb db,tools.jackson.databind.json.JsonMapper json,CrmManagementWorkflow workflow){this.db=db;this.json=json;this.workflow=workflow;}
 private void indexOrders(IdentityService.Actor a){
  for(var candidate:db.rows("SELECT c.id FROM crm_customer c WHERE c.enterprise_id=? AND c.mall_records IS NOT NULL AND NOT EXISTS(SELECT 1 FROM crm_customer_index_version v WHERE v.enterprise_id=c.enterprise_id AND v.customer_id=c.id AND v.version=c.version)",a.enterpriseId())){
   String c=str(candidate,"id");var row=db.lock("crm_customer",a.enterpriseId(),c);
   if(db.optional("SELECT customer_id FROM crm_customer_index_version WHERE enterprise_id=? AND customer_id=? AND version=?",a.enterpriseId(),c,number(row,"version")).isPresent())continue;
   db.update("DELETE FROM crm_customer_order_index WHERE enterprise_id=? AND customer_id=?",a.enterpriseId(),c);
   String raw=str(row,"mall_records");@SuppressWarnings("unchecked") List<Map<String,String>> records=raw==null?List.of():json.readValue(raw,List.class);
   for(int i=0;i<records.size();i++){var r=records.get(i);if(r.getOrDefault("订单编号","").isBlank()&&r.getOrDefault("商品信息","").isBlank())continue;db.update("INSERT INTO crm_customer_order_index(id,enterprise_id,customer_id,record_id,occurred_at,title,order_number,created_at) VALUES(?,?,?,?,?,?,?,?)",c+":"+i,a.enterpriseId(),c,String.valueOf(i),time(r.get("下单时间")),r.getOrDefault("商品信息","商城订单"),r.get("订单编号"),row.get("created_at"));}
   db.update("DELETE FROM crm_customer_index_version WHERE enterprise_id=? AND customer_id=?",a.enterpriseId(),c);db.update("INSERT INTO crm_customer_index_version(enterprise_id,customer_id,version) VALUES(?,?,?)",a.enterpriseId(),c,number(row,"version"));
  }
 }
 private static OffsetDateTime time(String value){if(value==null||value.isBlank())return null;try{return OffsetDateTime.parse(value);}catch(Exception ignored){}try{return LocalDateTime.parse(value.strip().replace(' ','T')).atZone(ZoneId.of("Asia/Shanghai")).toOffsetDateTime();}catch(Exception ignored){}try{return LocalDate.parse(value).atStartOfDay(ZoneId.of("Asia/Shanghai")).toOffsetDateTime();}catch(Exception ignored){return null;}}
 @Transactional
 public Map<String,Object> list(IdentityService.Actor a,String type,String customer,String executor,String keyword,String from,String to,String status,String cursor,int limit){return listScoped(a,type,customer,executor,keyword,from,to,status,cursor,limit,null);}
 private Map<String,Object> listScoped(IdentityService.Actor a,String type,String customer,String executor,String keyword,String from,String to,String status,String cursor,int limit,List<String> customers){
  if(!CustomerRecordAccess.full(a))throw BusinessException.forbidden();
  String kind=type==null||type.isBlank()?"ALL":type;
  if(!Set.of("ALL","FOLLOWUP","ACTIVITY","SERVICE","ENTITLEMENT","ORDER","PLAN").contains(kind))throw BusinessException.invalid("记录类型无效。");
  if(keyword!=null&&keyword.length()>128)throw BusinessException.invalid("搜索内容过长。");
  var parts=new ArrayList<String>();var args=new ArrayList<Object>();
  if(kind.equals("ALL")||kind.equals("FOLLOWUP"))add(parts,args,a,"SELECT CONCAT('F:',r.id) id,r.id record_id,'FOLLOWUP' record_type,r.customer_id,c.name customer_name,r.occurred_at event_at,r.occurred_at,r.created_at,r.content title,r.outcome note,r.executor_user_id,r.executor_name,CAST(NULL AS VARCHAR) status,r.next_contact_at FROM crm_customer_followup r JOIN crm_customer c ON c.id=r.customer_id AND c.enterprise_id=r.enterprise_id WHERE r.enterprise_id=?");
  if(kind.equals("ALL")||kind.equals("ACTIVITY"))add(parts,args,a,"SELECT CONCAT('A:',r.id) id,r.id record_id,'ACTIVITY' record_type,r.customer_id,c.name customer_name,CAST(CONCAT(r.occurred_on,' 00:00:00+08:00') AS TIMESTAMP WITH TIME ZONE) event_at,CAST(CONCAT(r.occurred_on,' 00:00:00+08:00') AS TIMESTAMP WITH TIME ZONE) occurred_at,r.created_at,r.title,r.note,r.executor_user_id,r.executor_name,CAST(NULL AS VARCHAR) status,CAST(NULL AS TIMESTAMP WITH TIME ZONE) next_contact_at FROM crm_customer_activity r JOIN crm_customer c ON c.id=r.customer_id AND c.enterprise_id=r.enterprise_id WHERE r.enterprise_id=?");
  if(kind.equals("ALL")||kind.equals("SERVICE"))add(parts,args,a,"SELECT CONCAT('S:',r.id) id,r.id record_id,'SERVICE' record_type,r.customer_id,c.name customer_name,r.occurred_at event_at,r.occurred_at,r.created_at,e.title,r.note,r.executor_user_id,r.executor_name,r.result status,CAST(NULL AS TIMESTAMP WITH TIME ZONE) next_contact_at FROM crm_customer_service_use r JOIN crm_customer c ON c.id=r.customer_id AND c.enterprise_id=r.enterprise_id JOIN crm_customer_entitlement e ON e.id=r.entitlement_id AND e.customer_id=r.customer_id AND e.enterprise_id=r.enterprise_id WHERE r.enterprise_id=?");
  if(kind.equals("ENTITLEMENT"))add(parts,args,a,"SELECT CONCAT('E:',r.id) id,r.id record_id,'ENTITLEMENT' record_type,r.customer_id,c.name customer_name,r.created_at event_at,r.created_at occurred_at,r.created_at,r.title,r.note,CAST(NULL AS VARCHAR) executor_user_id,CAST(NULL AS VARCHAR) executor_name,CASE WHEN r.enabled THEN 'ENABLED' ELSE 'DISABLED' END status,CAST(NULL AS TIMESTAMP WITH TIME ZONE) next_contact_at FROM crm_customer_entitlement r JOIN crm_customer c ON c.id=r.customer_id AND c.enterprise_id=r.enterprise_id WHERE r.enterprise_id=?");
  if(kind.equals("ALL")||kind.equals("ORDER")){indexOrders(a);add(parts,args,a,"SELECT CONCAT('O:',r.id) id,r.record_id,'ORDER' record_type,r.customer_id,c.name customer_name,COALESCE(r.occurred_at,r.created_at) event_at,r.occurred_at,r.created_at,r.title,r.order_number note,CAST(NULL AS VARCHAR) executor_user_id,CAST(NULL AS VARCHAR) executor_name,CAST(NULL AS VARCHAR) status,CAST(NULL AS TIMESTAMP WITH TIME ZONE) next_contact_at FROM crm_customer_order_index r JOIN crm_customer c ON c.id=r.customer_id AND c.enterprise_id=r.enterprise_id WHERE r.enterprise_id=?"+(kind.equals("ALL")?" AND r.occurred_at IS NOT NULL":""));}
  if(kind.equals("PLAN")){workflow.prepareLegacy(a);add(parts,args,a,"SELECT CONCAT('P:',r.id) id,r.id record_id,'PLAN' record_type,r.customer_id,c.name customer_name,r.due_at event_at,r.due_at occurred_at,r.created_at,r.instruction title,CAST(NULL AS VARCHAR) note,r.executor_user_id,r.executor_name,r.status,r.due_at next_contact_at FROM crm_customer_contact_plan r JOIN crm_customer c ON c.id=r.customer_id AND c.enterprise_id=r.enterprise_id WHERE r.enterprise_id=?");}
  String query="SELECT x.* FROM ("+String.join(" UNION ALL ",parts)+") x WHERE 1=1";
  if(customers!=null){if(customers.isEmpty())return fields("items",List.of(),"nextCursor",null);query+=" AND customer_id IN ("+String.join(",",Collections.nCopies(customers.size(),"?"))+")";args.addAll(customers);}
  if(customer!=null&&!customer.isBlank()){query+=" AND customer_id=?";args.add(customer);}if(executor!=null&&!executor.isBlank()){query+=" AND executor_user_id=?";args.add(executor);}
  if(keyword!=null&&!keyword.isBlank()){query+=" AND (LOWER(customer_name) LIKE ? ESCAPE '!' OR LOWER(title) LIKE ? ESCAPE '!')";args.add(Pages.like(keyword.strip().toLowerCase(Locale.ROOT)));args.add(Pages.like(keyword.strip().toLowerCase(Locale.ROOT)));}
  try{if(from!=null&&!from.isBlank()){query+=" AND occurred_at>=?";args.add(LocalDate.parse(from).atStartOfDay(ZoneId.of("Asia/Shanghai")).toOffsetDateTime());}if(to!=null&&!to.isBlank()){query+=" AND occurred_at<?";args.add(LocalDate.parse(to).plusDays(1).atStartOfDay(ZoneId.of("Asia/Shanghai")).toOffsetDateTime());}if(from!=null&&!from.isBlank()&&to!=null&&!to.isBlank()&&LocalDate.parse(from).isAfter(LocalDate.parse(to)))throw BusinessException.invalid("结束日期不能早于开始日期。");}catch(java.time.format.DateTimeParseException error){throw BusinessException.invalid("日期格式无效。");}
  if(status!=null&&!status.isBlank()){if(status.equals("OVERDUE")&&kind.equals("PLAN")){query+=" AND status='PENDING' AND event_at<?";args.add(OffsetDateTime.now());}else{if(!Set.of("PENDING","COMPLETED","CANCELLED","ENABLED","DISABLED").contains(status))throw BusinessException.invalid("状态无效。");query+=" AND status=?";args.add(status);}}
  String scope=(customers==null?"":String.join(",",customers))+a.enterpriseId()+":"+a.id()+":management-records:"+String.join("|",Arrays.asList(kind,customer==null?"":customer,executor==null?"":executor,keyword==null?"":keyword,from==null?"":from,to==null?"":to,status==null?"":status));
  return Pages.sqlPage(db,query,args,cursor,limit,scope,List.of("event_at","id"),!kind.equals("PLAN"),r->{var out=BusinessDb.view(r);out.remove("eventAt");out.put("type",str(r,"record_type"));out.remove("recordType");return out;});
 }
 @Transactional
 public Map<String,Object> timeline(IdentityService.Actor a,String month,String type,String keyword,String executor,String cursor,int limit){
  if(!CustomerRecordAccess.full(a))throw BusinessException.forbidden();
  YearMonth selected;try{selected=YearMonth.parse(month);if(selected.getYear()<1||selected.getYear()>9998)throw new IllegalArgumentException();}catch(Exception error){throw BusinessException.invalid("月份须为有效 YYYY-MM。");}
  String kind=type==null||type.isBlank()?"ALL":type;if(!Set.of("ALL","FOLLOWUP","ACTIVITY","SERVICE","ORDER").contains(kind))throw BusinessException.invalid("时间轴类型无效。");
  if(keyword!=null&&keyword.length()>128)throw BusinessException.invalid("搜索内容过长。");
  String sql="SELECT c.id,c.name,u.display_name owner_name FROM crm_customer c LEFT JOIN app_user u ON u.id=c.owner_user_id AND u.enterprise_id=c.enterprise_id WHERE c.enterprise_id=?";
  var args=new ArrayList<Object>(List.of(a.enterpriseId()));if(keyword!=null&&!keyword.isBlank()){sql+=" AND LOWER(c.name) LIKE ? ESCAPE '!'";args.add(Pages.like(keyword.strip().toLowerCase(Locale.ROOT)));}
  var page=Pages.sqlPage(db,sql,args,cursor,limit,a.enterpriseId()+":"+a.id()+":customer-board:"+month+":"+kind+":"+keyword+":"+executor,List.of("name","id"),false,BusinessDb::view);
  @SuppressWarnings("unchecked") var customers=(List<Map<String,Object>>)page.get("items");
  var ids=customers.stream().map(c->String.valueOf(c.get("id"))).toList();var events=new ArrayList<Map<String,Object>>();String next=null;
  if(!ids.isEmpty())do{
   var batch=listScoped(a,kind,null,executor,null,selected.atDay(1).toString(),selected.atEndOfMonth().toString(),null,next,100,ids);
   @SuppressWarnings("unchecked") var values=(List<Map<String,Object>>)batch.get("items");events.addAll(values);next=(String)batch.get("nextCursor");
  }while(next!=null);
  return fields("items",customers,"events",events,"month",month,"nextCursor",page.get("nextCursor"));
 }
 private static void add(List<String> parts,List<Object> args,IdentityService.Actor a,String query){parts.add(query);args.add(a.enterpriseId());}
}
