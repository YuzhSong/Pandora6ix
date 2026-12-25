package com.pandora6ix.backend;

import static com.pandora6ix.backend.repository.BusinessDb.*;

import static org.junit.jupiter.api.Assertions.*;

import com.pandora6ix.backend.repository.BusinessDb;
import com.pandora6ix.backend.service.NotificationService;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import tools.jackson.databind.json.JsonMapper;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;

@SpringBootTest
@AutoConfigureMockMvc
class BusinessApiIntegrationTests {
    // Seed a legacy, already-owned contract; maintenance tests do not use disabled creation endpoints.
    @Autowired org.springframework.context.ApplicationContext contractContext;
    private Map<String,Object> existingContract(Map<String,Object> input) throws Exception {
        var actor = new com.pandora6ix.backend.service.IdentityService.Actor(admin, enterprise, root, Set.of("ADMIN"), "fixture");
        var command = json.readValue(json.writeValueAsBytes(input), com.pandora6ix.backend.api.Contracts.EmploymentContract.class);
        Map<String,Object> saved = org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                contractContext.getBean("crmContracts"), "save", actor, null, command);
        return request("GET", "/crm/contracts/" + saved.get("id"), adminToken, null, 200);
    }

    @Autowired MockMvc mvc;
    @Autowired JsonMapper json;
    @Autowired BusinessDb db;
    @Autowired javax.sql.DataSource dataSource;
    @Autowired NotificationService notifications;
    @Autowired com.pandora6ix.backend.service.CredentialHandoffService credentialHandoffs;
    private static final String PASSWORD = "integration-password-123";
    private String domain,
            enterprise,
            root,
            department,
            team,
            admin,
            founder,
            manager,
            lead,
            employee,
            peer;
    private String adminToken, founderToken, managerToken, leadToken, employeeToken, peerToken;
    private LocalDate today;
    private int personnelFixtureNumber;

    private Map<String,Object> customerInput(String number, String phone, String email) {
        return fields("name", "同名客户", "source", "OTHER", "sourceCustomerId", number,
                "details", fields("phone", phone, "email", email));
    }

    @Test void customerContactUniquenessAndEditing() throws Exception {
        String path = "/crm/customers";
        var first = request("POST", path, founderToken, customerInput("a","13800000001"," One@Example.test "),201);
        var second = request("POST", path, founderToken, customerInput("b","13800000002","  "),201);
        request("POST", path, founderToken, customerInput("c","13800000003",null),201);
        assertTrue(str(request("POST",path,founderToken,customerInput("d","13800000001",null),409),"message").contains("手机号"));
        assertTrue(str(request("POST",path,founderToken,customerInput("e","13800000004","one@EXAMPLE.test"),409),"message").contains("邮箱"));
        assertTrue(str(request("POST",path,founderToken,customerInput("A","13800000004",null),409),"message").contains("编号"));
        var edit = fields("expectedVersion",0,"name","同名客户","details",fields("phone","13800000001","email","one@EXAMPLE.test"));
        request("PATCH",path+"/"+first.get("id"),adminToken,edit,200);
        var conflict = request("PATCH",path+"/"+second.get("id"),adminToken,edit,409);
        assertTrue(str(conflict,"message").contains("手机号、邮箱"));
        assertEquals(0,request("GET",path+"/"+second.get("id"),adminToken,null,200).get("version"));
        for (String column : List.of("phone","email")) {
            var violation = assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () ->
                    db.update("UPDATE crm_customer SET "+column+"=? WHERE id=?",
                        column.equals("phone") ? "13800000001" : "  ONE@example.test ", second.get("id")));
            var response = new com.pandora6ix.backend.api.error.GlobalExceptionHandler()
                    .handleIntegrity(violation, new org.springframework.mock.web.MockHttpServletRequest());
            assertEquals(409,response.getStatusCode().value());
            assertTrue(response.getBody().toString().contains(column.equals("phone") ? "手机号" : "邮箱"));
            assertFalse(response.getBody().toString().contains("example.test"));
        }
    }

    @Test void customerImportBlocksContactConflictsWithoutPartialWrites() throws Exception {
        var a = customerInput("x","13800000001","a@example.test");
        var b = customerInput("y","13800000001"," A@EXAMPLE.test ");
        a.put("rowNumber",2);
        b.put("rowNumber",4);
        String path = "/admin/crm/customer-imports";
        for (String suffix : List.of("/check","")) {
            var error = request("POST",path+suffix,founderToken,fields("rows",List.of(a,b)),409);
            assertTrue(str(error,"message").contains("手机号、邮箱"));
            assertEquals(4,items(fields("items",error.get("fieldErrors"))).getFirst().get("rowNumber"));
        }
        assertTrue(items(request("GET","/crm/customers",founderToken,null,200)).isEmpty());
        request("POST","/crm/customers",founderToken,customerInput("existing","13800000002","A@example.test"),201);
        b.put("details",fields("phone","13800000003"));
        var check = request("POST",path+"/check",founderToken,fields("rows",List.of(b)),200);
        assertEquals(List.of(),check.get("matches"));
        var error = request("POST",path,founderToken,fields("rows",List.of(b,a)),409);
        assertTrue(str(error,"message").contains("邮箱"));
        assertEquals(1,items(request("GET","/crm/customers",founderToken,null,200)).size());
    }

    @Test void customerConcurrentContactConflictsCommitOnlyOnce() throws Exception {
        for (boolean phone : List.of(true,false)) {
            var start = new java.util.concurrent.CyclicBarrier(2);
            try (var pool = Executors.newFixedThreadPool(2)) {
                var jobs = new ArrayList<java.util.concurrent.Future<Result>>();
                for (int i=0;i<2;i++) {
                    var body = customerInput("n"+phone+i,phone ? "13800000001" : "1380000001"+i,
                            phone ? null : (i==0 ? "Race@example.test" : " race@example.test "));
                    jobs.add(pool.submit(() -> {
                        start.await(10,TimeUnit.SECONDS);
                        return raw("POST","/crm/customers",founderToken,body);
                    }));
                }
                var results = List.of(jobs.get(0).get(15,TimeUnit.SECONDS), jobs.get(1).get(15,TimeUnit.SECONDS));
                assertEquals(List.of(201,409),results.stream().map(Result::status).sorted().toList());
                assertTrue(results.stream().filter(r -> r.status()==409).findFirst().orElseThrow().body().contains(phone ? "手机号" : "邮箱"));
            }
        }
    }

    @Test void customerPagesCapAtTenAndCountOnlyAuthorizedMatches() throws Exception {
        for(int i=0;i<151;i++) db.update("INSERT INTO crm_customer(id,enterprise_id,name,customer_type,source,source_customer_id) VALUES(?,?,?,'PERSONAL','OTHER',?)",
                "page-"+i,enterprise,String.format("Paged %03d",i),"page-"+i);
        var first=request("GET","/crm/customers?limit=20",founderToken,null,200);
        assertEquals(151,((Number)first.get("totalCount")).intValue());
        assertEquals(16,((Number)first.get("totalPages")).intValue());
        assertEquals(10,items(first).size());
        var current=first;int pages=1,total=items(first).size();
        while(current.get("nextCursor")!=null) {
            current=request("GET","/crm/customers?limit=20&cursor="+current.get("nextCursor"),founderToken,null,200);
            assertTrue(items(current).size()<=10);pages++;total+=items(current).size();
        }
        assertEquals(16,pages);assertEquals(151,total);assertEquals(1,items(current).size());
        var empty=request("GET","/crm/customers?keyword=absent",founderToken,null,200);
        assertEquals(0,((Number)empty.get("totalCount")).intValue());assertEquals(1,((Number)empty.get("totalPages")).intValue());
        db.update("UPDATE crm_customer SET owner_user_id=?,owner_expires_at=DATEADD('DAY',1,CURRENT_TIMESTAMP) WHERE enterprise_id=? AND id IN ('page-0','page-1')",employee,enterprise);
        var visible=request("GET","/crm/customers?ownership=mine",employeeToken,null,200);
        assertEquals(2,((Number)visible.get("totalCount")).intValue());
        var matched=request("GET","/crm/customers?ownership=mine&keyword=001",employeeToken,null,200);
        assertEquals(1,((Number)matched.get("totalCount")).intValue());
        request("GET","/crm/customers?limit=0",founderToken,null,422);
    }

    @Test void customerMembershipAndRequiredContactsRoundTrip() throws Exception {
        var body=fields("name","Binary member","customerType","PERSONAL","source","OTHER","sourceCustomerId","binary-member");
        request("POST","/crm/customers",founderToken,body,422);
        for(String phone:List.of("", "1234567890", "123456789012", "+8613800000000")) {
            body.put("details",fields("phone",phone));
            request("POST","/crm/customers",founderToken,body,422);
        }
        body.put("details",fields("phone","13800000000","email","missing-at"));
        request("POST","/crm/customers",founderToken,body,422);
        body.put("details",fields("phone","13800000000","isMember",false,"membershipNumber","old-number","membershipExpiresOn","2028-02-29"));
        var created=request("POST","/crm/customers",founderToken,body,201);
        String path="/crm/customers/"+created.get("id");
        var details=(Map<?,?>)created.get("details");
        assertEquals(false,details.get("isMember"));assertNull(details.get("membershipExpiresOn"));assertNull(details.get("membershipNumber"));
        assertFalse(details.containsKey("membershipTier"));assertFalse(details.containsKey("membershipStatus"));
        var edited=request("PATCH",path,founderToken,fields("expectedVersion",0,"name","Now member","customerType","PERSONAL",
                "details",fields("phone","13800000000","email","a@example.test","isMember",true,"membershipExpiresOn","2028-02-29")),200);
        assertEquals(true,((Map<?,?>)edited.get("details")).get("isMember"));
        assertEquals("2028-02-29",((Map<?,?>)edited.get("details")).get("membershipExpiresOn"));
        var renamed=request("PATCH",path,founderToken,fields("expectedVersion",1,"name","Renamed","customerType","PERSONAL"),200);
        assertEquals(edited.get("details"),renamed.get("details"));
    }

    @Test void crmHierarchyAndMembershipOrderingRespectCurrentGrants() throws Exception {
        var ids=new LinkedHashMap<String,String>();
        for(String tier:List.of("演出年卡","年卡","银卡","金卡","其他")) {
            var customer=request("POST","/crm/customers",founderToken,fields("name","Member "+tier,"customerType","PERSONAL","source","OTHER","sourceCustomerId",UUID.randomUUID().toString(),"details",fields("membershipTier",tier,"phone","1380000000"+ids.size(),"email","hidden"+ids.size()+"@example.test")),201);
            String id=str(customer,"id"); ids.put(tier,id);
            request("PATCH","/crm/customers/"+id+"/owner",founderToken,fields("expectedVersion",0,"ownerUserId",employee,"visibleFields",List.of("membershipTier","phone","records:followups")),200);
        }
        assertEquals(true,request("GET","/crm/customer-capabilities",managerToken,null,200).get("canViewSubordinates"));
        assertEquals(false,request("GET","/crm/customer-capabilities",employeeToken,null,200).get("canViewSubordinates"));
        assertTrue(items(request("GET","/crm/customers?ownership=mine",managerToken,null,200)).isEmpty());
        var expected=List.of("Member 其他","Member 年卡","Member 演出年卡","Member 金卡","Member 银卡");
        var ordered=new ArrayList<String>();String cursor=null;
        do {
            var page=request("GET","/crm/customers?ownership=subordinates&limit=2"+(cursor==null?"":"&cursor="+cursor),managerToken,null,200);
            for(var row:items(page)) { ordered.add(str(row,"name")); assertEquals(true,row.get("isMember")); assertEquals(employee,row.get("ownerUserId")); }
            cursor=(String)page.get("nextCursor");
        } while(cursor!=null);
        assertEquals(expected,ordered);
        String path="/crm/customers/"+ids.get("金卡");
        var details=(Map<?,?>)request("GET",path,managerToken,null,200).get("details");
        assertFalse(details.containsKey("email"));assertEquals("13800000003",details.get("phone"));
        request("GET",path+"/followups",managerToken,null,200);
        request("GET",path+"/activities",managerToken,null,403);
        request("GET",path,peerToken,null,404);
        request("GET","/crm/customers?ownership=subordinates",employeeToken,null,403);
        request("PATCH",path+"/owner",adminToken,fields("expectedVersion",1,"ownerUserId",peer),403);
        request("PATCH",path+"/owner",managerToken,fields("expectedVersion",1,"ownerUserId",peer),403);
        db.update("UPDATE app_user SET org_unit_id=? WHERE enterprise_id=? AND id=?",root,enterprise,employee);
        request("GET",path,managerToken,null,404);
        request("GET",path,employeeToken,null,200);
        db.update("UPDATE app_user SET org_unit_id=? WHERE enterprise_id=? AND id=?",team,enterprise,employee);
        // A role change is checked on the next request using the existing bearer session.
        db.update("DELETE FROM user_role WHERE enterprise_id=? AND user_id=?",enterprise,manager);
        db.update("INSERT INTO user_role(enterprise_id,user_id,role_code) VALUES(?,?,'EMPLOYEE')",enterprise,manager);
        request("GET",path,managerToken,null,404);
        assertEquals(false,request("GET","/crm/customer-capabilities",managerToken,null,200).get("canViewSubordinates"));
        db.update("DELETE FROM user_role WHERE enterprise_id=? AND user_id=?",enterprise,manager);
        db.update("INSERT INTO user_role(enterprise_id,user_id,role_code) VALUES(?,?,'DEPARTMENT_MANAGER')",enterprise,manager);
        assertEquals(true,request("GET","/crm/customer-capabilities",managerToken,null,200).get("canViewSubordinates"));
        request("GET",path,managerToken,null,200);
    }

    @Test void mallOrderExcelBatchesResolveExistingCustomersAndHistoricalPeriods() throws Exception {
        var a = request("POST", "/crm/customers", founderToken,
                fields("name","Same name","customerType","PERSONAL","source","MALL","sourceCustomerId","mall-batch-a","details",fields("phone","13800000001")),201);
        var b = request("POST", "/crm/customers", founderToken,
                fields("name","Same name","customerType","PERSONAL","source","MALL","sourceCustomerId","mall-batch-b","details",fields("phone","13800000002")),201);
        String aId=str(a,"id"), bId=str(b,"id"), aMall=str(a,"mallUserId"), bMall=str(b,"mallUserId");
        assertTrue(aMall.matches("cus[0-9]{4,20}"));
        assertNotEquals(aMall,bMall);
        String adminCustomer="/admin/crm/customers/";
        request("POST",adminCustomer+aId+"/mall-membership",adminToken,fields("startsOn","2024-01-01"),200);
        request("POST",adminCustomer+aId+"/mall-membership",adminToken,fields("startsOn","2025-02-01"),200);
        request("POST",adminCustomer+aId+"/mall-membership",adminToken,fields("startsOn","2025-03-01"),409);
        request("POST",adminCustomer+bId+"/mall-membership",adminToken,fields("startsOn","2025-02-01"),200);
        String orders="/admin/crm/mall-orders";
        var first=fields("rows",List.of(mallRow(2,aMall,"BATCH-A1","2025-03-01","300.00","已支付","12.30")));
        var preview=request("POST",orders+"/preview",adminToken,first,200);
        assertEquals(1,number(preview,"ready"));
        request("POST",orders+"/preview",employeeToken,first,403);
        assertTrue(items(request("GET",orders+"?customerId="+aId,adminToken,null,200)).isEmpty());
        assertEquals(1,number(request("POST",orders+"/import",adminToken,first,200),"imported"));
        var missing=fields("rows",List.of(mallRow(2,aMall,"MISSING-SAVINGS","2025-03-01","300.00","已支付")));
        assertEquals(1,number(request("POST",orders+"/preview",adminToken,missing,200),"errors"));
        assertEquals(0,number(request("POST",orders+"/import",adminToken,missing,200),"imported"));
        var next=fields("rows",List.of(
                mallRow(2,aMall,"BATCH-A1","2025-03-01","300.00","已支付"),
                mallRow(3,aMall,"BATCH-A2","2025-03-02T13:00:00","120.00","已支付","7.70"),
                mallRow(4,aMall,"BATCH-A3","2025-03-03","80.00","已支付","0"),
                mallRow(5,bMall,"BATCH-B1","2025-03-03","25.00","待支付","4.00"),
                mallRow(6,aMall,"BATCH-OLD","2024-11-26","50.00","已支付","3.50"),
                mallRow(7,aMall,"BATCH-GAP","2025-01-15","15.00","已支付"),
                mallRow(8,bMall,"BATCH-A1","2025-03-01","300.00","已支付"),
                mallRow(9,"cus999999","BATCH-UNKNOWN","2025-03-01","15.00","已支付")));
        var confirm=request("POST",orders+"/import",adminToken,next,200);
        assertEquals(4,number(confirm,"imported"));
        assertEquals(4,number(confirm,"errors"));
        var replay=request("POST",orders+"/import",adminToken,next,200);
        assertEquals(0,number(replay,"imported"));
        assertEquals(4,number(replay,"duplicates"));
        var conflict=fields("rows",List.of(mallRow(2,aMall,"BATCH-A1","2025-03-01","300.00","已支付","99.00")));
        assertEquals(1,number(request("POST",orders+"/import",adminToken,conflict,200),"errors"));
        var invalid=fields("rows",List.of(mallRow(2,aMall,"BATCH-INVALID","2025-03-01","300.00","已支付","1.234")));
        assertEquals(1,number(request("POST",orders+"/preview",adminToken,invalid,200),"errors"));
        var sameInBatch=fields("rows",List.of(
                mallRow(2,aMall,"BATCH-A1","2025-03-01","300.00","已支付","12.30"),
                mallRow(3,aMall,"BATCH-A1","2025-03-01","300.00","已支付","12.3")));
        assertEquals(2,number(request("POST",orders+"/import",adminToken,sameInBatch,200),"duplicates"));
        var zero=items(request("GET",orders+"?keyword=BATCH-A3",adminToken,null,200)).getFirst();
        assertEquals("0.00", ((Map<?,?>)zero.get("orderRecord")).get("本单已省金额"));
        // Keep a preexisting nullable order to exercise rollout compatibility.
        db.update("UPDATE crm_mall_order SET savings_amount=NULL WHERE enterprise_id=? AND id=?",enterprise,zero.get("id"));
        var periods=(List<?>)request("GET",adminCustomer+aId+"/mall-membership",adminToken,null,200).get("periods");
        assertEquals("500.00",((Map<?,?>)periods.get(0)).get("spending"));
        assertEquals("50.00",((Map<?,?>)periods.get(1)).get("spending"));
        assertEquals("20.00",((Map<?,?>)periods.get(0)).get("savings"));
        assertEquals(1,((Number)((Map<?,?>)periods.get(0)).get("missingSavingsCount")).intValue());
        assertEquals("3.50",((Map<?,?>)periods.get(1)).get("savings"));
        assertEquals(0,((Number)((Map<?,?>)periods.get(1)).get("missingSavingsCount")).intValue());
        // Re-import the same order with an explicit Excel savings value: fill NULL once, never insert it again.
        var fill=fields("rows",List.of(mallRow(2,aMall,"BATCH-A3","2025-03-03","80.00","已支付","4.25"),
                mallRow(3,aMall,"BATCH-A3","2025-03-03","80.00","已支付","4.25")));
        assertEquals(1,number(request("POST",orders+"/preview",adminToken,fill,200),"ready"));
        assertEquals(1,number(request("POST",orders+"/import",adminToken,fill,200),"imported"));
        assertEquals(2,number(request("POST",orders+"/import",adminToken,fill,200),"duplicates"));
        var filled=items(request("GET",orders+"?keyword=BATCH-A3",adminToken,null,200)).getFirst();
        assertEquals(zero.get("id"),filled.get("id"));
        assertEquals("4.25",((Map<?,?>)filled.get("orderRecord")).get("本单已省金额"));
        var updated=(List<?>)request("GET",adminCustomer+aId+"/mall-membership",adminToken,null,200).get("periods");
        assertEquals("500.00",((Map<?,?>)updated.get(0)).get("spending"));
        assertEquals("24.25",((Map<?,?>)updated.get(0)).get("savings"));
        assertEquals(0,((Number)((Map<?,?>)updated.get(0)).get("missingSavingsCount")).intValue());
        var filledConflict=fields("rows",List.of(mallRow(2,aMall,"BATCH-A3","2025-03-03","80.00","已支付","9.00")));
        assertEquals(1,number(request("POST",orders+"/import",adminToken,filledConflict,200),"errors"));
        var allB=(List<?>)request("GET",adminCustomer+bId+"/mall-membership",adminToken,null,200).get("periods");
        assertEquals(0,new java.math.BigDecimal((String)((Map<?,?>)allB.getFirst()).get("spending")).signum());
        assertEquals(0,new java.math.BigDecimal((String)((Map<?,?>)allB.getFirst()).get("savings")).signum());
        var aOrders=items(request("GET",orders+"?customerId="+aId,adminToken,null,200));
        assertEquals(4,aOrders.size());
        assertTrue(aOrders.stream().map(item -> (Map<?,?>)item.get("orderRecord"))
                .anyMatch(item -> "BATCH-A1".equals(item.get("订单编号")) && "12.30".equals(item.get("本单已省金额"))));
        var timeline=items(request("GET","/crm/customers/"+aId+"/timeline?type=ORDER_FOLLOWUP",adminToken,null,200));
        assertEquals(4,timeline.size());
        String recordId=str(timeline.getFirst(),"recordId");
        assertTrue(recordId.startsWith("mall-"));
        request("GET","/crm/customers/"+aId+"/service-records/ORDER/"+recordId,adminToken,null,200);
        request("GET","/crm/customers/"+bId+"/service-records/ORDER/"+recordId,adminToken,null,404);
        assertEquals(1,items(request("GET","/crm/customers?keyword="+aMall,adminToken,null,200)).size());
    }

    @Test void concurrentMallImportsAndCustomerCreationKeepUniqueIdentifiers() throws Exception {
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Map<String,Object>> createA = () -> request("POST","/crm/customers",founderToken,
                    fields("name","Parallel A","customerType","PERSONAL","source","MALL","sourceCustomerId","mall-par-a",
                            "details",fields("phone","13800000003")),201);
            Callable<Map<String,Object>> createB = () -> request("POST","/crm/customers",founderToken,
                    fields("name","Parallel B","customerType","PERSONAL","source","MALL","sourceCustomerId","mall-par-b",
                            "details",fields("phone","13800000004")),201);
            var created = executor.invokeAll(List.of(createA,createB));
            var a = created.getFirst().get();
            var b = created.getLast().get();
            assertNotEquals(str(a,"mallUserId"),str(b,"mallUserId"));
            String aPath="/admin/crm/customers/"+str(a,"id")+"/mall-membership";
            request("POST",aPath,adminToken,fields("startsOn","2025-02-01"),200);
            var command = fields("rows",List.of(mallRow(2,str(a,"mallUserId"),"MALL-CONCURRENT","2026-01-31","29.90","已支付","0")));
            Callable<Map<String,Object>> importOrder = () -> request("POST","/admin/crm/mall-orders/import",adminToken,command,200);
            var receipts = executor.invokeAll(List.of(importOrder,importOrder));
            assertEquals(1,number(receipts.getFirst().get(),"imported")+number(receipts.getLast().get(),"imported"));
            assertEquals(1,number(receipts.getFirst().get(),"duplicates")+number(receipts.getLast().get(),"duplicates"));
            var boundary = fields("rows",List.of(mallRow(2,str(a,"mallUserId"),"MALL-BOUNDARY","2026-02-01","19.90","已支付")));
            assertEquals(1,number(request("POST","/admin/crm/mall-orders/preview",adminToken,boundary,200),"errors"));
        }
    }

    private static Map<String,Object> mallRow(int rowNumber,String userId,String number,String date,String amount,String paid) {
        return mallRow(rowNumber,userId,number,date,amount,paid,null);
    }

    private static Map<String,Object> mallRow(int rowNumber,String userId,String number,String date,String amount,String paid,String savings) {
        return fields("rowNumber",rowNumber,"savings",savings,"values",fields("用户名称",userId,"会员备注","Same name","订单编号",number,
                "会员权益已省金额","1234.00","订单金额",amount,"实付金额",amount,"商品信息","演出纪念礼盒","订单状态","已完成","支付状态",paid,"下单时间",date));
    }

    private String historicalActivity(String customerId, String type, String day) {
        String activity = id();
        db.update("INSERT INTO crm_customer_activity(id,enterprise_id,customer_id,activity_type,title,occurred_on) VALUES(?,?,?,?,?,?)",
                activity,enterprise,customerId,type,"History",java.time.LocalDate.parse(day));
        return activity;
    }

    @Test void customerRetiredAndSecondaryContactGrantsDoNotLeak() throws Exception {
        var cmd = customerInput("secondary","13800000030",null);
        cmd.put("details",fields("phone","13800000030","mallRecords",List.of(fields(
                "订单编号","HISTORY","商品信息","Product","下单时间","2025-02-03","未中奖次数","99"))));
        String customer = str(request("POST","/crm/customers",founderToken,cmd,201),"id");
        String path = "/crm/customers/"+customer;
        String expiry = java.time.OffsetDateTime.now().plusDays(1).toString();
        var contacts = List.of(
                fields("userId",employee,"visibleFields",List.of("mall:商品信息"),"serviceInstruction","Sales","ownerExpiresAt",expiry),
                fields("userId",peer,"visibleFields",List.of("mall:订单编号","mall:下单时间"),"serviceInstruction","Check","ownerExpiresAt",expiry));
        request("PATCH",path+"/contacts",founderToken,fields("expectedVersion",0,"contacts",contacts),200);
        String oldActivity = historicalActivity(customer,"VISIT","2025-01-01");
        db.update("UPDATE crm_customer_contact SET granted_fields=CONCAT(granted_fields,',records:activities,mall:未中奖次数') WHERE customer_id=?",customer);
        var profile = request("GET",path,employeeToken,null,200);
        assertEquals(List.of("mall:商品信息"),profile.get("visibleFields"));
        assertEquals(Map.of("mallRecords",List.of(Map.of("商品信息","Product"))),profile.get("details"));
        assertEquals(0,items(request("GET",path+"/timeline",employeeToken,null,200)).size());
        request("GET",path+"/activities",employeeToken,null,403);
        request("GET",path+"/service-records/ACTIVITY/"+oldActivity,employeeToken,null,403);
        assertEquals(1,items(request("GET",path+"/activities",adminToken,null,200)).size());
        var event=items(request("GET",path+"/timeline",peerToken,null,200)).getFirst();
        assertEquals("商城订单",event.get("title"));
        assertEquals("HISTORY",event.get("note"));
        var detail=request("GET",path+"/service-records/ORDER/0",peerToken,null,200);
        assertEquals(Map.of("订单编号","HISTORY","下单时间","2025-02-03"),detail.get("orderRecord"));
        db.update("UPDATE crm_customer_contact SET expires_at=DATEADD('DAY',-1,CURRENT_TIMESTAMP) WHERE customer_id=? AND user_id=?",customer,peer);
        request("GET",path+"/service-records/ORDER/0",peerToken,null,404);
        assertEquals(profile.get("details"),request("GET",path,employeeToken,null,200).get("details"));
    }

    @Test void customerOrderSourcesAndFieldGrantsStayAligned() throws Exception {
        var command = customerInput("mixed","13800000010",null);
        command.put("details",fields("phone","13800000010","mallRecords",List.of(
                fields("会员备注","snapshot","活动参与次数","42"),
                fields("订单编号","OLD","商品信息","Legacy","下单时间","2025-02-03","手机号","13800000011"),
                fields("订单编号","UNDATED","商品信息","Old product"))));
        var customer = request("POST","/crm/customers",founderToken,command,201);
        String id=str(customer,"id"), path="/crm/customers/"+id, orders="/admin/crm/mall-orders";
        request("POST","/admin/crm/customers/"+id+"/mall-membership",adminToken,fields("startsOn","2025-01-01"),200);
        var row=mallRow(2,str(customer,"mallUserId"),"NEW","2025-03-01","100.00","已支付","5.00");
        assertEquals(1,number(request("POST",orders+"/import",adminToken,fields("rows",List.of(row)),200),"imported"));
        // A historical import left a second copy of the modern order. Retain it in storage only.
        var historical = new ArrayList<Object>((List<?>)((Map<?,?>)customer.get("details")).get("mallRecords"));
        historical.add(fields("订单编号","NEW","商品信息","Shadow","下单时间","2025-01-01"));
        db.update("UPDATE crm_customer SET mall_records=?, version=version+1 WHERE id=?",json.writeValueAsString(historical),id);
        var admin = request("GET",path,adminToken,null,200);
        assertEquals(3,((List<?>)admin.get("orderRecords")).size());
        assertEquals(4,((List<?>)((Map<?,?>)admin.get("details")).get("mallRecords")).size());
        var list=items(request("GET",orders+"?customerId="+id,adminToken,null,200));
        assertEquals(3,list.size());
        assertFalse(list.toString().contains("Shadow"));
        assertEquals(1,items(request("GET",orders+"?keyword=Legacy",adminToken,null,200)).size());
        assertEquals(3,items(request("GET","/admin/crm/records?type=ORDER&customerId="+id,adminToken,null,200)).size());
        request("GET",orders+"?customerId="+id,employeeToken,null,403);
        var events=items(request("GET",path+"/timeline?type=ORDER",adminToken,null,200));
        assertEquals(2,events.size());
        String modern=str(events.getFirst(),"recordId"), detail=path+"/service-records/ORDER/";
        assertTrue(modern.startsWith("mall-"));
        assertEquals("1",events.getLast().get("recordId"));
        request("GET",detail+"0",adminToken,null,404);
        request("GET",detail+"3",adminToken,null,404);
        request("GET",detail+modern,peerToken,null,404);
        int version=((Number)admin.get("version")).intValue();
        for (var obsolete : List.of("records:activities","mall:活动参与次数","mall:未中奖次数","mall:会员备注","mall:会员权益已省金额")) {
            request("PATCH",path+"/owner",founderToken,fields("expectedVersion",version,"ownerUserId",employee,
                    "visibleFields",List.of(obsolete)),422);
        }
        var grants = List.of("phone","email","source","contactName","membershipNumber","isMember","membershipExpiresOn",
                "records:followups","records:entitlements","mall:订单编号","mall:收货人","mall:手机号","mall:收货地址",
                "mall:交易单号","mall:快递公司","mall:快递单号","mall:商品信息","mall:订单金额","mall:实付金额",
                "mall:本单已省金额","mall:订单状态","mall:下单时间","mall:支付状态");
        request("PATCH",path+"/owner",founderToken,fields("expectedVersion",version++,"ownerUserId",employee,"visibleFields",grants),200);
        var profile=request("GET",path,employeeToken,null,200);
        assertEquals(new HashSet<>(grants),new HashSet<>((List<?>)profile.get("visibleFields")));
        var records=(List<?>)((Map<?,?>)profile.get("details")).get("mallRecords");
        assertEquals(admin.get("orderRecords"),records);
        assertFalse(records.toString().contains("会员备注"));
        assertEquals(events,items(request("GET",path+"/timeline?type=ORDER",employeeToken,null,200)));
        for (var event : events) {
            var record=request("GET",detail+event.get("recordId"),employeeToken,null,200).get("orderRecord");
            assertTrue(records.contains(record));
        }
        var cursor=str(request("GET",path+"/timeline?type=ORDER&limit=1",employeeToken,null,200),"nextCursor");
        assertNotNull(cursor);
        request("PATCH",path+"/owner",founderToken,fields("expectedVersion",version++,"ownerUserId",employee,
                "visibleFields",List.of("phone","mall:下单时间")),200);
        var reduced=request("GET",path,employeeToken,null,200);
        assertFalse(reduced.containsKey("orderRecords"));
        assertEquals(List.of(Map.of("下单时间","2025-03-01"),Map.of("下单时间","2025-02-03")),
                ((Map<?,?>)reduced.get("details")).get("mallRecords"));
        request("GET",path+"/timeline?type=ORDER&cursor="+cursor,employeeToken,null,422);
        for (var event : items(request("GET",path+"/timeline?type=ORDER",employeeToken,null,200))) {
            assertEquals("商城订单",event.get("title"));
            assertNull(event.get("note"));
            var data = (Map<?,?>)request("GET",detail+event.get("recordId"),employeeToken,null,200).get("orderRecord");
            assertEquals(Set.of("下单时间"),data.keySet());
        }
        request("PATCH",path+"/owner",founderToken,fields("expectedVersion",version++,"ownerUserId",employee,
                "visibleFields",List.of("mall:手机号","mall:本单已省金额")),200);
        var partial = (Map<?,?>)request("GET",path,employeeToken,null,200).get("details");
        assertEquals(Map.of("mallRecords",List.of(Map.of("本单已省金额","5.00"),Map.of("手机号","13800000011"))),partial);
        assertEquals(Map.of("本单已省金额","5.00"),request("GET",detail+modern,employeeToken,null,200).get("orderRecord"));
        assertTrue(items(request("GET",path+"/timeline",employeeToken,null,200)).isEmpty());
        request("PATCH",path+"/owner",founderToken,fields("expectedVersion",version++,"ownerUserId",employee,
                "visibleFields",List.of("phone")),200);
        assertEquals(Map.of("phone","13800000010"),request("GET",path,employeeToken,null,200).get("details"));
        request("GET",detail+modern,employeeToken,null,404);
        request("GET",detail+"1",employeeToken,null,404);
        request("PATCH",path+"/owner",founderToken,fields("expectedVersion",version++,"ownerUserId",null),200);
        for (var url : List.of(path,path+"/timeline",detail+modern,detail+"1")) request("GET",url,employeeToken,null,404);
        request("PATCH",path+"/owner",founderToken,fields("expectedVersion",version,"ownerUserId",employee,"visibleFields",grants),200);
        db.update("UPDATE crm_customer SET owner_expires_at=DATEADD('DAY',-1,CURRENT_TIMESTAMP) WHERE id=?",id);
        db.update("UPDATE crm_customer_contact SET expires_at=DATEADD('DAY',-1,CURRENT_TIMESTAMP) WHERE customer_id=?",id);
        for (var url : List.of(path,path+"/timeline",detail+modern,detail+"1")) request("GET",url,employeeToken,null,404);
        assertEquals(3,((List<?>)request("GET",path,adminToken,null,200).get("orderRecords")).size());
    }

    @Test void customerMultipleContactsAreIndependentAndReallocatable() throws Exception {
        var customer=request("POST","/crm/customers",founderToken,fields("name","Multi contact","customerType","PERSONAL","source","MALL","sourceCustomerId","multi-contact","details",fields("phone","13800000000")),201);
        String id=str(customer,"id"),path="/crm/customers/"+id;
        String future=OffsetDateTime.now(ZoneOffset.UTC).plusDays(5).toString();
        var blank=List.of(fields("userId",employee,"visibleFields",List.of("phone"),"serviceInstruction"," ","ownerExpiresAt",future));
        request("PATCH",path+"/contacts",founderToken,fields("expectedVersion",0,"contacts",blank),422);
        var two=List.of(
                fields("userId",employee,"visibleFields",List.of("phone","records:followups"),"serviceInstruction","Visit service","ownerExpiresAt",future),
                fields("userId",peer,"visibleFields",List.of("email","records:entitlements"),"serviceInstruction","Salon service","ownerExpiresAt",future));
        var assigned=request("PATCH",path+"/contacts",founderToken,fields("expectedVersion",0,"contacts",two),200);
        request("PATCH",path+"/owner",founderToken,fields("expectedVersion",assigned.get("version")),409);
        assertEquals(2,((java.util.List<?>)request("GET",path+"/contacts",founderToken,null,200).get("items")).size());
        // Each contact sees only their own granted fields.
        var employeeDetail=(Map<?,?>)request("GET",path,employeeToken,null,200).get("details");
        assertTrue(employeeDetail.containsKey("phone"));assertFalse(employeeDetail.containsKey("email"));
        var peerProfile=request("GET",path,peerToken,null,200);
        var peerDetail=(Map<?,?>)peerProfile.get("details");
        assertTrue(peerDetail.containsKey("email"));assertFalse(peerDetail.containsKey("phone"));
        assertEquals("Salon service",peerProfile.get("serviceInstruction"));
        assertEquals(peer,peerProfile.get("ownerUserId"));
        var peerContacts=(List<?>)request("GET",path+"/contacts",peerToken,null,200).get("items");
        assertEquals(1,peerContacts.size());
        assertEquals(peer,((Map<?,?>)peerContacts.getFirst()).get("userId"));
        db.update("UPDATE app_user SET org_unit_id=? WHERE enterprise_id=? AND id=?",root,enterprise,peer);
        try {
            request("GET",path+"/activities",managerToken,null,403);
            var managerContacts=(List<?>)request("GET",path+"/contacts",managerToken,null,200).get("items");
            assertEquals(1,managerContacts.size());
            assertEquals(employee,((Map<?,?>)managerContacts.getFirst()).get("userId"));
        } finally {
            db.update("UPDATE app_user SET org_unit_id=? WHERE enterprise_id=? AND id=?",team,enterprise,peer);
        }
        // Both contacts can record the record type they were granted.
        request("GET",path+"/followups",employeeToken,null,200);
        request("GET",path+"/entitlements",peerToken,null,200);
        request("GET",path+"/activities",peerToken,null,403);
        request("GET",path+"/activities",employeeToken,null,403);
        // Adding a third contact while retaining the two existing ones.
        var three=List.of(
                fields("userId",employee,"visibleFields",List.of("phone","records:followups"),"serviceInstruction","Visit service","ownerExpiresAt",future),
                fields("userId",peer,"visibleFields",List.of("email","records:entitlements"),"serviceInstruction","Salon service","ownerExpiresAt",future),
                fields("userId",lead,"visibleFields",List.of("phone"),"serviceInstruction","Lead service","ownerExpiresAt",future));
        request("PATCH",path+"/contacts",founderToken,fields("expectedVersion",(int)assigned.get("version"),"contacts",three),200);
        assertEquals(3,((java.util.List<?>)request("GET",path+"/contacts",founderToken,null,200).get("items")).size());
        // Revoking one contact leaves the others intact.
        var one=List.of(fields("userId",peer,"visibleFields",List.of("email","records:entitlements"),"serviceInstruction","Salon service","ownerExpiresAt",future));
        var afterRevoke=request("PATCH",path+"/contacts",founderToken,fields("expectedVersion",(int)assigned.get("version")+1,"contacts",one),200);
        assertEquals(1,((java.util.List<?>)request("GET",path+"/contacts",founderToken,null,200).get("items")).size());
        request("GET",path,employeeToken,null,404);
        request("GET",path,peerToken,null,200);
    }

    @Test void obsoleteCustomerTaskAssignmentIsRejectedWithoutSideEffects() throws Exception {
        var customer=request("POST","/crm/customers",founderToken,fields("name","Standalone","customerType","PERSONAL","source","OTHER","sourceCustomerId","standalone", "details", fields("phone", "13800000000")),201);
        var body=taskBody("DELEGATED",List.of(employee,peer),List.of(),null);
        body.put("customerAssignment",fields("customerId",customer.get("id"),"expectedCustomerVersion",0,"ownerUserId",employee,"visibleFields",List.of("phone")));
        request("POST","/tasks",founderToken,body,422);
        body.put("recurrence",fields("frequency","DAILY","interval",1));
        request("POST","/tasks/recurring",founderToken,body,422);
        assertNull(db.entity("crm_customer",enterprise,str(customer,"id")).get("owner_user_id"));
        assertEquals(0,number(db.entity("crm_customer",enterprise,str(customer,"id")),"version"));
    }

    @Test void expiringContactRevokesEmployeeAndIndirectManagerAndAllowsReallocation() throws Exception {
        var create=fields("name","Expiring","customerType","PERSONAL","source","OTHER","sourceCustomerId","expiry","details",fields("phone","13800000000","email","hidden@example.test"));
        request("POST","/crm/customers",employeeToken,create,403);
        request("POST","/crm/customers",adminToken,create,403);
        var customer=request("POST","/crm/customers",founderToken,create,201);
        String id=str(customer,"id"),path="/crm/customers/"+id;
        request("PATCH",path+"/owner",founderToken,fields("expectedVersion",0,"ownerUserId",employee,"ownerExpiresAt",null),422);
        request("PATCH",path+"/owner",founderToken,fields("expectedVersion",0,"ownerUserId",employee,"ownerExpiresAt",OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(1).toString()),422);
        request("PATCH",path+"/owner",employeeToken,fields("expectedVersion",0,"ownerUserId",employee),403);
        request("PATCH",path+"/owner",founderToken,fields("expectedVersion",0,"ownerUserId",employee,"visibleFields",List.of("phone","records:followups")),200);
        assertEquals(Set.of("phone"),((Map<?,?>)request("GET",path,employeeToken,null,200).get("details")).keySet());
        request("GET",path,managerToken,null,200);
        db.update("UPDATE crm_customer SET owner_expires_at=? WHERE enterprise_id=? AND id=?",OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(1),enterprise,id);
        request("GET",path+"/followups",employeeToken,null,404);
        request("GET",path,managerToken,null,404);
        assertTrue(items(request("GET","/crm/customers?ownership=mine",employeeToken,null,200)).isEmpty());
        var expired=request("GET",path,founderToken,null,200);
        assertNull(expired.get("ownerUserId"));assertNull(expired.get("ownerExpiresAt"));
        request("PATCH",path+"/owner",founderToken,fields("expectedVersion",expired.get("version"),"ownerUserId",peer,"visibleFields",List.of("email")),200);
        request("GET",path,employeeToken,null,404);request("GET",path,peerToken,null,200);
    }

    @Test void webRelationshipsKeepManualInvitationsAndIndividualAwardsScoped() throws Exception {
        String eventPath = "/admin/crm/internal-events";
        String awardPath = "/admin/crm/member-awards";
        var first = request("POST", "/crm/customers", founderToken, fields(
                "name", "Art salon guest", "customerType", "PERSONAL", "source", "OTHER",
                "sourceCustomerId", UUID.randomUUID().toString(), "details", fields("phone", "13800000000")), 201);
        var second = request("POST", "/crm/customers", founderToken, fields(
                "name", "Concert guest", "customerType", "PERSONAL", "source", "OTHER",
                "sourceCustomerId", UUID.randomUUID().toString(), "details", fields("phone", "13800000001")), 201);
        var event = fields("title", "Private studio visit", "eventDate", "2026-12-28",
                "location", "Studio", "customerIds", List.of(first.get("id"), second.get("id")));
        request("POST", eventPath, managerToken, event, 403);
        request("POST", eventPath, founderToken, event, 201);
        var filtered = items(request("GET", eventPath + "?keyword=Concert", founderToken, null, 200));
        assertEquals(1, filtered.size());
        assertEquals(2, ((List<?>) ((Map<?, ?>) filtered.getFirst()).get("guests")).size());
        assertTrue(items(request("GET", eventPath + "?to=2026-12-27", founderToken, null, 200)).isEmpty());
        assertEquals(1, items(request("GET", eventPath + "?from=2026-12-28&to=2026-12-28", founderToken, null, 200)).size());
        request("GET", eventPath, employeeToken, null, 403);
        var award = fields("customerId", first.get("id"), "month", "2026-12", "kind", "DRAW",
                "title", "Fragrance box", "valueAmount", new java.math.BigDecimal("680.25"));
        request("POST", awardPath, adminToken, award, 403);
        request("POST", awardPath, founderToken, award, 201);
        var awards = items(request("GET", awardPath + "?month=2026-12&kind=DRAW&customerId=" + first.get("id"), founderToken, null, 200));
        assertEquals(1, awards.size());
        assertEquals("Fragrance box", ((Map<?, ?>) awards.getFirst()).get("title"));
        assertEquals(0, items(request("GET", awardPath + "?kind=GIFT&month=2026-12", founderToken, null, 200)).size());
        request("GET", awardPath, managerToken, null, 403);
    }

    @Test void personalDailyItemsPersistAndStayPrivateAcrossAccounts() throws Exception {
        String path = "/personal-daily-items";
        String id = UUID.randomUUID().toString();
        var item = fields("id", id, "date", "2026-12-04", "endDate", "2026-12-05",
                "startMinute", 1320, "endMinute", 60, "content", "Write report", "done", false);
        request("GET", path, null, null, 401);
        assertEquals("Write report", request("POST", path, employeeToken, item, 201).get("content"));
        assertEquals(1, items(request("GET", path, employeeToken, null, 200)).size());
        assertEquals(0, items(request("GET", path, peerToken, null, 200)).size());
        request("GET", path + "/" + id, peerToken, null, 404);
        request("PUT", path + "/" + id, peerToken, item, 404);
        request("DELETE", path + "/" + id, peerToken, null, 404);
        // Migration retry is idempotent and cannot overwrite a later edit.
        var changed = new LinkedHashMap<>(item);
        changed.put("content", "Updated report");
        changed.put("done", true);
        request("PUT", path + "/" + id, employeeToken, changed, 200);
        assertEquals("Updated report", request("POST", path, employeeToken, item, 201).get("content"));
        assertEquals("Updated report", request("GET", path + "/" + id, session(employee), null, 200).get("content"));
        assertEquals(true, request("GET", path + "/" + id, employeeToken, null, 200).get("done"));
        String second = UUID.randomUUID().toString();
        var other = new LinkedHashMap<>(item);
        other.put("id", second);
        request("POST", path, employeeToken, other, 201);
        var firstPage = request("GET", path + "?limit=1", employeeToken, null, 200);
        assertNotNull(firstPage.get("nextCursor"));
        assertEquals(1, items(request("GET", path + "?limit=1&cursor=" + firstPage.get("nextCursor"), employeeToken, null, 200)).size());
        request("DELETE", path + "/" + id, employeeToken, null, 200);
        request("GET", path + "/" + id, employeeToken, null, 404);
        assertEquals(1, db.rows("SELECT id FROM personal_daily_item WHERE enterprise_id=? AND owner_user_id=?",
                enterprise, employee).size());
    }

    @Test void sharedCompletionNotifiesEveryoneAndAcceptsOrRejectsAsOneTask() throws Exception {
        var task=createTask(managerToken,"DELEGATED",List.of(employee,peer));
        reviewDecision(founderToken,task,"APPROVE");
        String taskId=str(task,"id"), relation=assignment(taskId,employee), peerRelation=assignment(taskId,peer);
        String key=UUID.randomUUID().toString();
        var body=fields("expectedVersion",1,"workStatus","COMPLETED","note","Shared result");
        var submitted=request("PATCH","/task-assignments/"+relation+"/status",employeeToken,body,200,"Idempotency-Key",key);
        assertEquals(submitted,request("PATCH","/task-assignments/"+relation+"/status",employeeToken,body,200,"Idempotency-Key",key));
        String completion=(String)((Map<?,?>)submitted.get("completionRequest")).get("id");
        assertEquals("AWAITING_ACCEPTANCE",request("GET","/tasks/"+taskId,peerToken,null,200).get("completionStatus"));
        assertEquals("AWAITING_ACCEPTANCE",db.entity("task_assignment",enterprise,peerRelation).get("execution_status"));
        assertEquals("COMPLETED",db.entity("task_assignment",enterprise,peerRelation).get("work_status"));
        assertEquals(3,db.rows("SELECT id FROM notification WHERE enterprise_id=? AND dedupe_key=?",enterprise,completion+"|STATUS|REQUESTED").size());
        assertEquals(1,number(request("GET","/task-completion-requests/pending-count",managerToken,null,200),"count"));
        request("PATCH","/task-assignments/"+peerRelation+"/status",peerToken,fields("expectedVersion",1,"workStatus","COMPLETED"),409);
        request("POST","/task-completion-requests/"+completion+"/decision",peerToken,fields("expectedVersion",0,"decision","ACCEPT"),404);
        request("POST","/task-completion-requests/"+completion+"/decision",managerToken,fields("expectedVersion",99,"decision","ACCEPT"),409);
        assertEquals("AWAITING_ACCEPTANCE",db.entity("task",enterprise,taskId).get("completion_status"));
        request("POST","/task-completion-requests/"+completion+"/decision",managerToken,fields("expectedVersion",0,"decision","REJECT"),200);
        assertEquals("NOT_COMPLETED",request("GET","/tasks/"+taskId,peerToken,null,200).get("completionStatus"));
        for(String assignment:List.of(relation,peerRelation)) assertEquals("ACTIVE",db.entity("task_assignment",enterprise,assignment).get("execution_status"));
        assertEquals(3,db.rows("SELECT id FROM notification WHERE enterprise_id=? AND dedupe_key=?",enterprise,completion+"|STATUS|REJECTED").size());
        var again=request("PATCH","/task-assignments/"+peerRelation+"/status",peerToken,fields("expectedVersion",3,"workStatus","COMPLETED"),200);
        String second=(String)((Map<?,?>)again.get("completionRequest")).get("id");
        request("POST","/task-completion-requests/"+second+"/decision",managerToken,fields("expectedVersion",0,"decision","ACCEPT"),200);
        assertEquals("COMPLETED",request("GET","/tasks/"+taskId,employeeToken,null,200).get("completionStatus"));
        for(String assignment:List.of(relation,peerRelation)) assertEquals("COMPLETED",db.entity("task_assignment",enterprise,assignment).get("execution_status"));
        assertEquals(3,db.rows("SELECT id FROM notification WHERE enterprise_id=? AND dedupe_key=?",enterprise,second+"|STATUS|ACCEPTED").size());
        assertEquals(1,db.rows("SELECT id FROM task_progress_record WHERE enterprise_id=? AND assignment_id=? AND note='Shared result'",enterprise,relation).size());
    }

    @Test void overdueTasksEmitOneDeadlineDatedMessageUntilAccepted() throws Exception {
        var task=createTask(founderToken,"DELEGATED",List.of(employee,peer));
        String taskId=str(task,"id"), relation=assignment(taskId,employee);
        // Use the enterprise time zone for the task interval, including when it crosses midnight.
        var deadline = ZonedDateTime.now(ZoneId.of("Asia/Shanghai")).minusMinutes(10);
        var start = deadline.minusHours(1);
        db.update("UPDATE task SET start_date=?,end_date=?,start_minute=?,end_minute=?,time_kind='TIMED'"
                        + " WHERE enterprise_id=? AND id=?",
                start.toLocalDate(), deadline.toLocalDate(), start.toLocalTime().toSecondOfDay() / 60,
                deadline.toLocalTime().toSecondOfDay() / 60, enterprise, taskId);
        notifications.scanDeadlines();
        String key=taskId+"|OVERDUE|"+deadline.toLocalDate();
        assertEquals(2,db.rows("SELECT id FROM notification WHERE enterprise_id=? AND dedupe_key=?",
                enterprise,key).size());
        // 重复扫描：去重键（任务+截止日期）保证不再产生第二条
        notifications.scanDeadlines();
        assertEquals(2,db.rows("SELECT id FROM notification WHERE enterprise_id=? AND dedupe_key=?",
                enterprise,key).size());
        // 执行人提交完成进入待验收后，不再对该任务的截止发逾期消息
        var detail=request("GET","/tasks/"+taskId,employeeToken,null,200);
        @SuppressWarnings("unchecked")
        long version=number(((List<Map<String,Object>>)detail.get("authorizedAssignments")).stream()
                .filter(a->relation.equals(str(a,"id"))).findFirst().orElseThrow(),"version");
        request("PATCH","/task-assignments/"+relation+"/status",employeeToken,
                fields("expectedVersion",version,"workStatus","COMPLETED"),200);
        notifications.scanDeadlines();
        assertEquals(2,db.rows("SELECT id FROM notification WHERE enterprise_id=? AND dedupe_key LIKE ?",
                enterprise,taskId+"|OVERDUE|%").size());
    }

    @Test void taskViewsCarryLatestVisibleProgressNote() throws Exception {
        var task=createTask(managerToken,"DELEGATED",List.of(employee,peer));
        reviewDecision(founderToken,task,"APPROVE");
        String taskId=str(task,"id"), relation=assignment(taskId,employee), peerRelation=assignment(taskId,peer);
        assertNull(listedProgressNote(managerToken,"created",taskId));
        request("POST","/task-assignments/"+relation+"/progress-records",employeeToken,fields("expectedVersion",1,"progressPercent",30,"note","Employee note"),201);
        request("POST","/task-assignments/"+peerRelation+"/progress-records",peerToken,fields("expectedVersion",1,"progressPercent",40,"note","Peer note"),201);
        request("POST","/task-assignments/"+peerRelation+"/progress-records",peerToken,fields("expectedVersion",2,"progressPercent",50,"note","  "),201);
        db.update("UPDATE task_progress_record SET recorded_at=recorded_at - INTERVAL '1' MINUTE WHERE enterprise_id=? AND assignment_id=?",enterprise,relation);
        // 创建人能看到两位执行人的记录：取较新的非空备注；空白备注不覆盖
        assertEquals("Peer note",listedProgressNote(managerToken,"created",taskId));
        assertEquals("Peer note",request("GET","/tasks/"+taskId,managerToken,null,200).get("latestProgressNote"));
        // 执行情况展示全部执行人；进度备注同样覆盖全部执行关系（取较新的非空备注）
        assertEquals(java.util.Set.of(relation,peerRelation),new java.util.HashSet<>(taskAssignments(request("GET","/tasks/"+taskId,employeeToken,null,200)).stream().map(r->r.get("id")).toList()));
        assertEquals("Peer note",listedProgressNote(employeeToken,"mine",taskId));
    }

    private Object listedProgressNote(String token,String scope,String taskId) throws Exception {
        return items(request("GET","/tasks?scope="+scope,token,null,200)).stream()
                .filter(t->taskId.equals(t.get("id"))).findFirst().orElseThrow().get("latestProgressNote");
    }

    @Test void sharedCreatorRecipientCannotVerifyPeerSubmission() throws Exception {
        var task=createTask(managerToken,"DELEGATED",List.of(manager,employee));reviewDecision(founderToken,task,"APPROVE");
        String taskId=str(task,"id"), relation=assignment(taskId,employee);
        var submitted=request("PATCH","/task-assignments/"+relation+"/status",employeeToken,fields("expectedVersion",1,"workStatus","COMPLETED"),200);
        String completion=(String)((Map<?,?>)submitted.get("completionRequest")).get("id");
        assertEquals(0,number(request("GET","/task-completion-requests/pending-count",managerToken,null,200),"count"));
        assertEquals(1,number(request("GET","/task-completion-requests/pending-count",founderToken,null,200),"count"));
        request("POST","/task-completion-requests/"+completion+"/decision",managerToken,fields("expectedVersion",0,"decision","ACCEPT"),404);
        request("POST","/task-completion-requests/"+completion+"/decision",founderToken,fields("expectedVersion",0,"decision","ACCEPT"),200);
        assertEquals("COMPLETED",request("GET","/tasks/"+taskId,employeeToken,null,200).get("completionStatus"));
    }

    @Test void sharedCompletionRollsBackAllMembersAndNotificationsOnFailure() throws Exception {
        var task=createTask(managerToken,"DELEGATED",List.of(employee,peer));reviewDecision(founderToken,task,"APPROVE");
        String taskId=str(task,"id"), relation=assignment(taskId,employee);
        String constraint="shared_failure_"+UUID.randomUUID().toString().replace("-","");
        db.update("ALTER TABLE task_assignment ADD CONSTRAINT "+constraint+" CHECK (enterprise_id <> '"+enterprise+"' OR recipient_user_id <> '"+peer+"' OR execution_status <> 'AWAITING_ACCEPTANCE')");
        try {
            request("PATCH","/task-assignments/"+relation+"/status",employeeToken,fields("expectedVersion",1,"workStatus","COMPLETED","note","Must roll back"),409);
            assertEquals("NOT_COMPLETED",db.entity("task",enterprise,taskId).get("completion_status"));
            assertEquals(2,db.rows("SELECT id FROM task_assignment WHERE enterprise_id=? AND task_id=? AND execution_status='ACTIVE' AND version=1",enterprise,taskId).size());
            assertEquals(0,db.rows("SELECT r.id FROM task_completion_request r JOIN task_assignment a ON a.id=r.assignment_id WHERE r.enterprise_id=? AND a.task_id=?",enterprise,taskId).size());
            assertEquals(0,db.rows("SELECT id FROM notification WHERE enterprise_id=? AND task_id=? AND dedupe_key LIKE '%|STATUS|REQUESTED'",enterprise,taskId).size());
            assertEquals(0,db.rows("SELECT id FROM task_progress_record WHERE enterprise_id=? AND assignment_id=?",enterprise,relation).size());
        } finally {db.update("ALTER TABLE task_assignment DROP CONSTRAINT "+constraint);}
    }

    @Test void sharedConcurrentCompletionCreatesOneRequest() throws Exception {
        var task=createTask(managerToken,"DELEGATED",List.of(employee,peer));reviewDecision(founderToken,task,"APPROVE");
        String taskId=str(task,"id"), a=assignment(taskId,employee), b=assignment(taskId,peer);
        var start=new CountDownLatch(1);
        try(var executor=Executors.newFixedThreadPool(2)) {
            var first=executor.submit(() -> {start.await();return raw("PATCH","/task-assignments/"+a+"/status",employeeToken,fields("expectedVersion",1,"workStatus","COMPLETED","note","A"));});
            var second=executor.submit(() -> {start.await();return raw("PATCH","/task-assignments/"+b+"/status",peerToken,fields("expectedVersion",1,"workStatus","COMPLETED","note","B"));});
            start.countDown();
            int x=first.get(20,TimeUnit.SECONDS).status(),y=second.get(20,TimeUnit.SECONDS).status();
            assertTrue((x==200&&y==409)||(x==409&&y==200),x+"/"+y);
        }
        assertEquals(1,db.rows("SELECT r.id FROM task_completion_request r JOIN task_assignment a ON a.id=r.assignment_id AND a.enterprise_id=r.enterprise_id WHERE r.enterprise_id=? AND a.task_id=?",enterprise,taskId).size());
        assertEquals(2,db.rows("SELECT id FROM task_assignment WHERE enterprise_id=? AND task_id=? AND execution_status='AWAITING_ACCEPTANCE'",enterprise,taskId).size());
        assertEquals(1,db.rows("SELECT r.id FROM task_progress_record r JOIN task_assignment a ON a.id=r.assignment_id WHERE r.enterprise_id=? AND a.task_id=?",enterprise,taskId).size());
    }

    @Test void sharedPendingCompletionProtectsMembershipAndResolvesLegacyRequestsOnce() throws Exception {
        var task=createTask(founderToken,"DELEGATED",List.of(employee,peer));
        String taskId=str(task,"id"),a=assignment(taskId,employee),b=assignment(taskId,peer);
        request("PATCH","/task-assignments/"+a+"/status",employeeToken,fields("expectedVersion",0,"workStatus","COMPLETED"),200);
        String legacy=UUID.randomUUID().toString();
        db.update("INSERT INTO task_completion_request(id,enterprise_id,assignment_id,requested_by_user_id) VALUES(?,?,?,?)",legacy,enterprise,b,peer);
        assertEquals(1,number(request("GET","/task-completion-requests/pending-count",founderToken,null,200),"count"));
        var queue=items(request("GET","/task-completion-requests?scope=pending",founderToken,null,200));assertEquals(1,queue.size());
        // 列表必须携带 taskId（客户端据此直接跳任务详情）
        assertEquals(taskId,str(queue.getFirst(),"taskId"));
        var patch=revision(0,"Must not lose requester");patch.put("recipientIds",List.of(peer));
        request("PATCH","/tasks/"+taskId,founderToken,patch,409);
        assertEquals("Task",db.entity("task",enterprise,taskId).get("title"));
        assertEquals(2,db.rows("SELECT id FROM task_assignment WHERE enterprise_id=? AND task_id=? AND current_member=TRUE",enterprise,taskId).size());
        String completion=str(queue.getFirst(),"id");
        request("POST","/task-completion-requests/"+completion+"/decision",founderToken,fields("expectedVersion",0,"decision","ACCEPT"),200);
        assertEquals("ACCEPTED",db.entity("task_completion_request",enterprise,legacy).get("decision"));
        request("POST","/task-completion-requests/"+legacy+"/decision",founderToken,fields("expectedVersion",0,"decision","REJECT"),409);
    }

    @Test
    void recurringTasksAreIndependentAndRetriesAreIdempotent() throws Exception {
        var body = taskBody("PERSONAL", List.of(), List.of(), null);
        body.put("startDate", today.plusDays(1).toString());
        body.put("endDate", today.plusDays(3).toString());
        body.put("recurrence", fields("frequency", "DAILY", "interval", 1));
        String key = UUID.randomUUID().toString();
        var first = request("POST", "/tasks/recurring", founderToken, body, 201, "Idempotency-Key", key);
        assertEquals(3, first.get("occurrenceCount"));
        var retry = request("POST", "/tasks/recurring", founderToken, body, 201, "Idempotency-Key", key);
        assertEquals(first.get("id"), retry.get("id"));
        var rows = db.rows("SELECT * FROM task WHERE enterprise_id=? AND series_id=? ORDER BY start_date", enterprise, first.get("seriesId"));
        assertEquals(3, rows.size());
        assertEquals(rows.get(0).get("start_date"), rows.get(0).get("end_date"));
        request("POST", "/tasks/" + first.get("id") + "/complete", founderToken, fields("expectedAssignmentVersion", 0), 200);
        var states = db.rows("SELECT a.execution_status FROM task_assignment a JOIN task t ON t.enterprise_id=a.enterprise_id AND t.id=a.task_id WHERE t.enterprise_id=? AND t.series_id=? ORDER BY t.start_date", enterprise, first.get("seriesId"));
        assertEquals("COMPLETED", states.get(0).get("execution_status"));
        assertEquals("ACTIVE", states.get(1).get("execution_status"));
        request("GET", "/tasks/" + first.get("id"), peerToken, null, 404);
    }

    @Test
    void recurringValidationDoesNotPersistPartialTasks() throws Exception {
        var body = taskBody("PERSONAL", List.of(), List.of(), null);
        body.put("startDate", today.plusDays(1).toString());
        body.put("endDate", today.plusDays(3).toString());
        body.put("timeKind", "TIMED"); body.put("startTime", "10:00"); body.put("endTime", "09:00");
        body.put("recurrence", fields("frequency", "DAILY", "interval", 1));
        request("POST", "/tasks/recurring", founderToken, body, 422, "Idempotency-Key", UUID.randomUUID().toString());
        assertTrue(db.rows("SELECT id FROM task WHERE enterprise_id=?", enterprise).isEmpty());
        body.put("endTime", "11:00"); body.put("tagIds", List.of("missing-tag"));
        request("POST", "/tasks/recurring", founderToken, body, 422, "Idempotency-Key", UUID.randomUUID().toString());
        assertTrue(db.rows("SELECT id FROM task WHERE enterprise_id=?", enterprise).isEmpty());
    }

    @Test
    void recurringEmployeeTasksUseOneGroupApproval() throws Exception {
        var body = taskBody("PERSONAL", List.of(), List.of(), null);
        body.put("startDate", today.plusDays(1).toString());
        body.put("endDate", today.plusDays(2).toString());
        body.put("recurrence", fields("frequency", "DAILY", "interval", 1));
        var first = request("POST", "/tasks/recurring", employeeToken, body, 201, "Idempotency-Key", UUID.randomUUID().toString());
        var reviews = db.rows("SELECT r.* FROM task_review r JOIN task t ON t.enterprise_id=r.enterprise_id AND t.id=r.task_id WHERE t.enterprise_id=? AND t.series_id=? ORDER BY t.start_date", enterprise, first.get("seriesId"));
        assertEquals(1, reviews.size());
        assertTrue(str(reviews.get(0), "submitted_snapshot").contains("recurrenceLabel"));
        request("POST", "/task-reviews/" + reviews.get(0).get("id") + "/decision", leadToken,
                fields("expectedVersion", 0, "decision", "APPROVE"), 200);
        var tasks = db.rows("SELECT review_status FROM task WHERE enterprise_id=? AND series_id=? ORDER BY start_date", enterprise, first.get("seriesId"));
        assertEquals("APPROVED", tasks.get(0).get("review_status"));
        assertEquals("APPROVED", tasks.get(1).get("review_status"));
    }

    @Test
    void recurringFailureInSecondOccurrenceRollsBackWholeBatch() throws Exception {
        var body = taskBody("PERSONAL", List.of(), List.of(), null);
        body.put("startDate", today.plusDays(1).toString());
        body.put("endDate", today.plusDays(3).toString());
        body.put("recurrence", fields("frequency", "DAILY", "interval", 1));
        String constraint = "recurring_failure_" + UUID.randomUUID().toString().replace("-", "");
        db.update("ALTER TABLE task ADD CONSTRAINT " + constraint + " CHECK (enterprise_id <> '" + enterprise + "' OR start_date <> DATE '" + today.plusDays(2) + "')");
        try {
            request("POST", "/tasks/recurring", founderToken, body, 409, "Idempotency-Key", UUID.randomUUID().toString());
            assertTrue(db.rows("SELECT id FROM task WHERE enterprise_id=?", enterprise).isEmpty());
            assertTrue(db.rows("SELECT id FROM task_assignment WHERE enterprise_id=?", enterprise).isEmpty());
        } finally {
            db.update("ALTER TABLE task DROP CONSTRAINT " + constraint);
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String,Object>> recurringScopeRows(String token,String id) throws Exception {
        return (List<Map<String,Object>>)request("GET","/tasks/"+id+"/scope",token,null,200).get("items");
    }
    @SuppressWarnings("unchecked")
    private List<Map<String,Object>> recurringVersions(List<Map<String,Object>> rows) {
        return rows.stream().map(t->{
            var assignment=((List<Map<String,Object>>)t.get("authorizedAssignments")).getFirst();
            return fields("taskId",t.get("id"),"taskVersion",t.get("version"),"assignmentId",assignment.get("id"),"assignmentVersion",assignment.get("version"));
        }).toList();
    }
    private Map<String,Object> recurringFixture(String token) throws Exception {
        var body=taskBody("PERSONAL",List.of(),List.of(),null);
        body.put("startDate",today.plusDays(1).toString()); body.put("endDate",today.plusDays(3).toString());
        body.put("recurrence",fields("frequency","DAILY","interval",1));
        return request("POST","/tasks/recurring",token,body,201,"Idempotency-Key",UUID.randomUUID().toString());
    }

    @Test void recurringScopedEditsPreservePastAndRequireNewApprovals() throws Exception {
        var first=recurringFixture(employeeToken);
        request("POST","/task-reviews/"+first.get("reviewId")+"/decision",leadToken,fields("expectedVersion",0,"decision","APPROVE"),200);
        var rows=recurringScopeRows(employeeToken,str(first,"id")).stream().sorted(Comparator.comparing(t->t.get("startDate").toString())).toList();
        var selected=rows.get(1);
        var command=fields("expectedVersion",selected.get("version"),"title","Edited future","description","Revised","priorityLevel",4,
                "timeKind","ALL_DAY","startDate",selected.get("startDate"),"endDate",selected.get("endDate"),"tagIds",List.of());
        request("POST","/tasks/"+selected.get("id")+"/scoped-edit",employeeToken,
                fields("scope","THIS_AND_FUTURE","task",command,"versions",recurringVersions(rows)),200,"Idempotency-Key",UUID.randomUUID().toString());
        var editReviews=db.rows("SELECT id FROM task_review WHERE enterprise_id=? AND review_kind='EDIT'",enterprise);
        assertEquals(2,editReviews.size());
        for(var review:editReviews) request("POST","/task-reviews/"+review.get("id")+"/decision",leadToken,fields("expectedVersion",0,"decision","APPROVE"),200);
        var updated=db.rows("SELECT title,start_date,occurrence_date FROM task WHERE enterprise_id=? AND series_id=? ORDER BY occurrence_date",enterprise,first.get("seriesId"));
        assertEquals("Task",updated.get(0).get("title")); assertEquals("Edited future",updated.get(1).get("title")); assertEquals("Edited future",updated.get(2).get("title"));
        assertEquals(3,db.rows("SELECT id FROM task_review WHERE enterprise_id=?",enterprise).size());
        var stale=fields("scope","THIS_AND_FUTURE","task",command,"versions",recurringVersions(rows));
        request("POST","/tasks/"+selected.get("id")+"/scoped-edit",employeeToken,stale,409,"Idempotency-Key",UUID.randomUUID().toString());
        request("POST","/tasks/"+selected.get("id")+"/scoped-edit",peerToken,stale,404,"Idempotency-Key",UUID.randomUUID().toString());
    }

    @Test void personalCompletionPreservesSavedNotesAndRetries() throws Exception {
        var task=request("POST","/tasks",founderToken,taskBody("PERSONAL",List.of(),List.of(),null),201);
        String id=str(task,"id"), relation=assignment(id,founder);
        var before=db.entity("task_assignment",enterprise,relation);
        request("POST","/task-assignments/"+relation+"/progress-records",founderToken,
                fields("expectedVersion",before.get("version"),"note","Saved stage"),201);
        var rows=List.of(request("GET","/tasks/"+id,founderToken,null,200));
        var body=fields("scope","SINGLE","workStatus","COMPLETED","note","Final stage","versions",recurringVersions(rows));
        String key=UUID.randomUUID().toString();
        var completed=request("POST","/tasks/"+id+"/scoped-status",founderToken,body,200,"Idempotency-Key",key);
        assertEquals(completed,request("POST","/tasks/"+id+"/scoped-status",founderToken,body,200,"Idempotency-Key",key));
        request("POST","/tasks/"+id+"/scoped-status",founderToken,body,409,"Idempotency-Key",UUID.randomUUID().toString());
        var notes=db.rows("SELECT note FROM task_progress_record WHERE enterprise_id=? AND assignment_id=?",enterprise,relation);
        assertEquals(2,notes.size());
        assertEquals(Set.of("Saved stage","Final stage"),notes.stream().map(n->n.get("note")).collect(java.util.stream.Collectors.toSet()));
        assertTrue(request("GET","/tasks/"+id,founderToken,null,200).toString().contains("Saved stage"));
    }

    @Test void recurringScopedCompletionAndUndoPreserveOtherOccurrences() throws Exception {
        var first=recurringFixture(founderToken);
        var rows=recurringScopeRows(founderToken,str(first,"id")).stream().sorted(Comparator.comparing(t->t.get("startDate").toString())).toList();
        var selected=rows.get(1);
        request("POST","/tasks/"+selected.get("id")+"/scoped-status",founderToken,
                fields("scope","THIS_AND_FUTURE","workStatus","COMPLETED","note","Recurring final stage","versions",recurringVersions(rows)),200,"Idempotency-Key",UUID.randomUUID().toString());
        assertEquals(2,db.rows("SELECT id FROM task_progress_record WHERE enterprise_id=? AND note=?",enterprise,"Recurring final stage").size());
        var states=db.rows("SELECT a.execution_status FROM task_assignment a JOIN task t ON t.enterprise_id=a.enterprise_id AND t.id=a.task_id WHERE t.enterprise_id=? AND t.series_id=? ORDER BY t.occurrence_date",enterprise,first.get("seriesId"));
        assertEquals(List.of("ACTIVE","COMPLETED","COMPLETED"),states.stream().map(t->t.get("execution_status")).toList());
        var current=recurringScopeRows(founderToken,str(selected,"id"));
        request("POST","/tasks/"+selected.get("id")+"/scoped-status",founderToken,
                fields("scope","SINGLE","workStatus","NOT_STARTED","versions",recurringVersions(current)),200,"Idempotency-Key",UUID.randomUUID().toString());
        states=db.rows("SELECT a.execution_status FROM task_assignment a JOIN task t ON t.enterprise_id=a.enterprise_id AND t.id=a.task_id WHERE t.enterprise_id=? AND t.series_id=? ORDER BY t.occurrence_date",enterprise,first.get("seriesId"));
        assertEquals(List.of("ACTIVE","ACTIVE","COMPLETED"),states.stream().map(t->t.get("execution_status")).toList());
    }

    @Test void recurringGroupRejectAndStaleFutureStatusAreAtomic() throws Exception {
        var pending=recurringFixture(employeeToken);
        request("POST","/task-reviews/"+pending.get("reviewId")+"/decision",leadToken,fields("expectedVersion",0,"decision","REJECT"),200);
        assertTrue(db.rows("SELECT review_status FROM task WHERE enterprise_id=? AND series_id=?",enterprise,pending.get("seriesId")).stream().allMatch(t->"REJECTED".equals(t.get("review_status"))));
        var first=recurringFixture(founderToken);
        var rows=recurringScopeRows(founderToken,str(first,"id"));
        var selected=rows.getFirst();
        var versions=recurringVersions(rows);
        versions.getLast().put("assignmentVersion",99);
        request("POST","/tasks/"+first.get("id")+"/scoped-status",founderToken,
                fields("scope","THIS_AND_FUTURE","workStatus","COMPLETED","versions",versions),409,"Idempotency-Key",UUID.randomUUID().toString());
        assertTrue(db.rows("SELECT a.execution_status FROM task_assignment a JOIN task t ON t.enterprise_id=a.enterprise_id AND t.id=a.task_id WHERE t.enterprise_id=? AND t.series_id=?",enterprise,first.get("seriesId")).stream().allMatch(t->"ACTIVE".equals(t.get("execution_status"))));
    }

    @BeforeEach
    void setUp() throws Exception {
        domain = "tests-" + UUID.randomUUID();
        today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        var initialized =
                request(
                        "POST",
                        "/admin/enterprise-initializations",
                        null,
                        fields(
                                "loginDomain",
                                domain,
                                "name",
                                "Test enterprise",
                                "businessTimezone",
                                "Asia/Shanghai",
                                "adminLoginName",
                                "admin",
                                "adminPassword",
                                PASSWORD,
                                "adminDisplayName",
                                "Administrator"),
                        201,
                        "X-Bootstrap-Token",
                        "integration-tests-only-bootstrap");
        enterprise = (String) initialized.get("id");
        root = (String) initialized.get("rootOrgUnitId");
        admin = (String) initialized.get("adminUserId");
        adminToken = login("admin");
        department = createOrg("Department", "DEPARTMENT", root);
        team = createOrg("Team", "TEAM", department);
        founder = createUser("founder", root, null, List.of("FOUNDER"));
        manager = createUser("manager", department, founder, List.of("DEPARTMENT_MANAGER"));
        lead = createUser("lead", team, manager, List.of("TEAM_LEAD"));
        employee = createUser("employee", team, lead, List.of("EMPLOYEE"));
        peer = createUser("peer", team, lead, List.of("EMPLOYEE"));
        // Seed credentials directly for most fixtures; login is separately exercised through the
        // public API.
        founderToken = session(founder);
        managerToken = session(manager);
        leadToken = session(lead);
        employeeToken = session(employee);
        peerToken = session(peer);
    }

    private String createOrg(String name, String kind, String parent) throws Exception {
        return (String)
                request(
                                "POST",
                                "/admin/org-units",
                                adminToken,
                                fields("name", name, "kind", kind, "parentId", parent),
                                201)
                        .get("id");
    }

    private String createUser(String login, String org, String supervisor, List<String> roles)
            throws Exception {
        return (String)
                request(
                                "POST",
                                "/admin/users",
                                adminToken,
                                fields(
                                        "loginName",
                                        login,
                                        "password",
                                        PASSWORD,
                                        "displayName",
                                        login,
                                        "orgUnitId",
                                        org,
                                        "supervisorUserId",
                                        supervisor,
                                        "jobTitle",
                                        "Developer",
                                        "roles",
                                        roles, "gender", "MALE", "idNumber", String.format(Locale.ROOT, "000000200001010%03d", ++personnelFixtureNumber),
                                        "phoneNumber", String.format(Locale.ROOT, "+86 13800000%03d", personnelFixtureNumber)),
                                201)
                        .get("id");
    }

    private String login(String name) throws Exception {
        return (String)
                request(
                                "POST",
                                "/auth/login",
                                null,
                                fields(
                                        "enterpriseDomain",
                                        domain,
                                        "loginName",
                                        name,
                                        "password",
                                        PASSWORD),
                                200)
                        .get("accessToken");
    }

    @Test
    void managerReplacementTransfersPeopleAtomicallyAndPreservesCredentials() throws Exception {
        String oldHash=str(db.entity("app_user",enterprise,manager),"password_hash"), nextHash=str(db.entity("app_user",enterprise,peer),"password_hash");
        var command=fields("expectedVersion",0,"successorUserId",peer,"successorExpectedVersion",1,"successorJobTitle","Department manager","formerJobTitle","Staff");
        request("POST","/admin/users/"+manager+"/manager-replacement",adminToken,command,409);
        assertEquals(manager,str(db.entity("app_user",enterprise,lead),"supervisor_user_id"));
        assertEquals(0,db.rows("SELECT id FROM personnel_change WHERE enterprise_id=?",enterprise).size());
        command.put("successorExpectedVersion",0);
        request("POST","/admin/users/"+manager+"/manager-replacement",employeeToken,command,403);
        var result=request("POST","/admin/users/"+manager+"/manager-replacement",adminToken,command,200);
        assertEquals(3,items(result).size());
        assertEquals(lead,user(manager).get("supervisorUserId")); assertEquals(team,user(manager).get("orgUnitId"));
        assertEquals(List.of("EMPLOYEE"),user(manager).get("roles"));
        assertTrue(((List<?>)user(peer).get("roles")).contains("DEPARTMENT_MANAGER")); assertEquals(department,user(peer).get("orgUnitId"));
        assertEquals(founder,user(peer).get("supervisorUserId")); assertEquals(peer,user(lead).get("supervisorUserId"));
        assertEquals(lead,user(employee).get("supervisorUserId"));
        assertEquals(oldHash,str(db.entity("app_user",enterprise,manager),"password_hash"));
        assertEquals(nextHash,str(db.entity("app_user",enterprise,peer),"password_hash"));
        request("GET","/me",managerToken,null,401); request("GET","/me",peerToken,null,401); request("GET","/me",leadToken,null,401);
        assertEquals(3,db.rows("SELECT id FROM personnel_change WHERE enterprise_id=?",enterprise).size());
        request("POST","/admin/users/"+manager+"/departure",adminToken,fields("expectedVersion",1,"departureDate",today.toString()),200);
        assertEquals("DEPARTED",user(manager).get("employmentStatus"));
    }

    @Test
    void managerVacancyIsBlockedEvenWithoutDirectReports() throws Exception {
        db.update("UPDATE app_user SET supervisor_user_id=NULL WHERE enterprise_id=? AND supervisor_user_id=?",enterprise,founder);
        var result=request("POST","/admin/users/"+founder+"/departure",adminToken,fields("expectedVersion",0,"departureDate",today.toString()),409);
        assertTrue(json.writeValueAsString(result).contains("MANAGER_SUCCESSOR_REQUIRED"));
        db.update("UPDATE app_user SET supervisor_user_id=NULL WHERE enterprise_id=? AND supervisor_user_id=?",enterprise,manager);
        request("POST","/admin/users/"+manager+"/departure",adminToken,fields("expectedVersion",0,"departureDate",today.toString()),409);
        request("PATCH","/admin/users/"+manager,adminToken,fields("expectedVersion",0,"displayName","manager","orgUnitId",department,"supervisorUserId",null,"jobTitle","Manager","status","DISABLED","roles",List.of("DEPARTMENT_MANAGER")),409);
        request("POST","/admin/users/"+manager+"/job-change",adminToken,fields("expectedVersion",0,"jobTitle","Staff","orgUnitId",department,"supervisorUserId",null,"roles",List.of("EMPLOYEE")),409);
        assertEquals("ACTIVE",user(manager).get("status"));
        assertEquals(0,db.rows("SELECT id FROM personnel_change WHERE enterprise_id=?",enterprise).size());
    }

    @Test
    void departureSeparatesEmploymentAndRevokesCredentialsWithoutDeletingHistory() throws Exception {
        var before=user(employee);
        String hash=str(db.entity("app_user",enterprise,employee),"password_hash");
        request("POST","/admin/users/"+employee+"/job-change",adminToken,fields("expectedVersion",0,"jobTitle","Lead","orgUnitId",team,"supervisorUserId",manager,"roles",List.of("EMPLOYEE","TEAM_LEAD")),422);
        request("POST","/admin/users/"+employee+"/departure",employeeToken,fields("expectedVersion",0,"departureDate",today.toString()),403);
        request("POST","/admin/users/"+employee+"/departure",adminToken,fields("expectedVersion",1,"departureDate",today.toString()),409);
        request("POST","/admin/users/"+employee+"/departure",adminToken,fields("expectedVersion",0,"departureDate",today.plusDays(1).toString()),422);
        var departed=request("POST","/admin/users/"+employee+"/departure",adminToken,fields("expectedVersion",0,"departureDate",today.toString()),200);
        assertEquals("DEPARTED",departed.get("employmentStatus")); assertEquals("DISABLED",departed.get("status"));
        assertEquals(today.toString(),departed.get("departureDate")); assertEquals(before.get("idNumber"),departed.get("idNumber"));
        assertEquals(hash,str(db.entity("app_user",enterprise,employee),"password_hash"));
        request("GET","/me",employeeToken,null,401);
        request("POST","/auth/login",null,fields("enterpriseDomain",domain,"loginName","employee","password",PASSWORD),401);
        assertTrue(db.rows("SELECT * FROM credential_handoff WHERE enterprise_id=? AND user_id=?",enterprise,employee).isEmpty());
        request("POST","/admin/users/"+employee+"/password-reset",adminToken,fields("expectedVersion",1,"newPassword",PASSWORD),409);
        request("PATCH","/admin/users/"+employee,adminToken,fields("expectedVersion",1,"displayName","employee","orgUnitId",team,"supervisorUserId",lead,"jobTitle","Developer","status","ACTIVE","roles",List.of("EMPLOYEE")),409);
        request("POST","/admin/users/"+employee+"/job-change",adminToken,fields("expectedVersion",1,"jobTitle","Lead","orgUnitId",team,"supervisorUserId",manager,"roles",List.of("TEAM_LEAD")),409);
        var changes=request("GET","/admin/users/"+employee+"/personnel-changes",adminToken,null,200);
        String serialized=json.writeValueAsString(changes);
        assertTrue(serialized.contains("DEPARTURE")); assertFalse(serialized.contains("password")); assertFalse(serialized.contains("idNumber"));
        request("GET","/admin/users/"+employee+"/personnel-changes",peerToken,null,403);
        String other=UUID.randomUUID().toString();
        request("POST","/admin/users/"+other+"/departure",adminToken,fields("expectedVersion",0,"departureDate",today.toString()),404);
        request("GET","/admin/users/"+other+"/personnel-changes",adminToken,null,404);
        String foreignEnterprise=UUID.randomUUID().toString(), foreignUser=UUID.randomUUID().toString();
        db.update("INSERT INTO enterprise(id,login_domain,name) VALUES(?,?,?)",foreignEnterprise,"foreign-"+foreignEnterprise,"Other company");
        db.update("INSERT INTO app_user(id,enterprise_id,login_name,password_hash,display_name) VALUES(?,?,?,?,?)",foreignUser,foreignEnterprise,"foreign",hash,"Other employee");
        request("GET","/admin/users/"+foreignUser+"/personnel-changes",adminToken,null,404);
        request("POST","/admin/users/"+foreignUser+"/departure",adminToken,fields("expectedVersion",0,"departureDate",today.toString()),404);
        request("POST","/admin/users/"+foreignUser+"/job-change",adminToken,fields("expectedVersion",0,"jobTitle","changed","roles",List.of("EMPLOYEE")),404);
        assertEquals("IN_SERVICE",db.entity("app_user",foreignEnterprise,foreignUser).get("employment_status"));
    }

    @Test
    void jobChangeKeepsAccountAndProfileAndValidatesReporting() throws Exception {
        var before=user(employee);
        String hash=str(db.entity("app_user",enterprise,employee),"password_hash");
        request("POST","/admin/users/"+employee+"/job-change",adminToken,fields("expectedVersion",0,"jobTitle","Lead","orgUnitId",team,"supervisorUserId",lead,"roles",List.of("TEAM_LEAD")),422);
        var occupied=request("POST","/admin/users/"+employee+"/job-change",adminToken,fields("expectedVersion",0,"jobTitle","Team manager","orgUnitId",team,"supervisorUserId",manager,"roles",List.of("TEAM_LEAD")),409);
        assertEquals("LEADERSHIP_ROLE_TAKEN", occupied.get("code"));
        String vacantTeam = createOrg("Vacant Team", "TEAM", department);
        var changed=request("POST","/admin/users/"+employee+"/job-change",adminToken,fields("expectedVersion",0,"jobTitle","Team manager","orgUnitId",vacantTeam,"supervisorUserId",manager,"roles",List.of("TEAM_LEAD")),200);
        assertEquals(before.get("loginName"),changed.get("loginName")); assertEquals(before.get("idNumber"),changed.get("idNumber"));
        assertEquals(before.get("phoneNumber"),changed.get("phoneNumber")); assertEquals("IN_SERVICE",changed.get("employmentStatus"));
        assertEquals(hash,str(db.entity("app_user",enterprise,employee),"password_hash"));
        request("GET","/me",employeeToken,null,401);
        assertNotNull(login("employee"));
        var history=request("GET","/admin/users/"+employee+"/personnel-changes",adminToken,null,200);
        assertTrue(json.writeValueAsString(history).contains("JOB_CHANGE"));
        var personnelHistory=items(history).getFirst();
        assertEquals("Vacant Team",((Map<?,?>)personnelHistory.get("afterValues")).get("orgUnitName"));
        assertEquals("Administrator",personnelHistory.get("actorName"));
        var operationPage=request("GET","/admin/operation-logs?module=PERSONNEL&action=JOB_CHANGE",adminToken,null,200);
        assertEquals(1,items(operationPage).size());
        assertEquals(1,operationPage.get("total"));
        assertNotNull(operationPage.get("snapshotToken"));
        var operation=items(operationPage).getFirst();
        assertEquals("调整员工职位",operation.get("summary"));
        assertEquals(0,items(request("GET","/admin/operation-logs?module=ACCOUNT&action=UPDATE",adminToken,null,200)).size());
        var detail=request("GET","/admin/operation-logs/"+operation.get("id"),adminToken,null,200);
        assertEquals(0,((Number)((Map<?,?>)detail.get("before")).get("version")).intValue());
        assertEquals(1,((Number)((Map<?,?>)detail.get("after")).get("version")).intValue());
        assertEquals(2,((List<?>)detail.get("versions")).size());
        assertEquals(0,((Number)((Map<?,?>)((List<?>)detail.get("versions")).getFirst()).get("version")).intValue());
        String serializedOperation=json.writeValueAsString(detail);
        assertTrue(serializedOperation.contains("Team manager"));
        assertFalse(serializedOperation.contains(str(before, "idNumber")));
        assertFalse(serializedOperation.contains(str(before, "phoneNumber")));
        db.update("UPDATE org_unit SET name='Renamed Team' WHERE enterprise_id=? AND id=?",enterprise,team);
        var detailAfterRename=request("GET","/admin/operation-logs/"+operation.get("id"),adminToken,null,200);
        assertTrue(json.writeValueAsString(detailAfterRename).contains("Team"));
        assertFalse(json.writeValueAsString(detailAfterRename).contains("Renamed Team"));
        db.update("UPDATE app_user SET display_name='Current renamed administrator' WHERE enterprise_id=? AND id=?", enterprise, admin);
        var oldActorSearch = request("GET", "/admin/operation-logs?module=PERSONNEL&action=JOB_CHANGE&keyword=Administrator", adminToken, null, 200);
        assertEquals(1, items(oldActorSearch).size());
        assertEquals("Administrator", ((Map<?, ?>) items(oldActorSearch).getFirst().get("actor")).get("displayName"));
        db.update("UPDATE operation_log SET actor_display_name=NULL,actor_login_name=NULL WHERE id=?", operation.get("id"));
        var unknownActor = request("GET", "/admin/operation-logs?module=PERSONNEL&action=JOB_CHANGE", adminToken, null, 200);
        assertNull(((Map<?, ?>) items(unknownActor).getFirst().get("actor")).get("displayName"));
        request("GET","/admin/operation-logs?module=ACCOUNT&snapshotToken="+operationPage.get("snapshotToken"),adminToken,null,422);
        request("GET","/admin/operation-logs",peerToken,null,403);
        request("POST","/admin/users/"+lead+"/job-change",adminToken,fields("expectedVersion",0,"jobTitle","Member","orgUnitId",team,"supervisorUserId",manager,"roles",List.of("EMPLOYEE")),409);
        request("POST","/admin/users/"+lead+"/departure",adminToken,fields("expectedVersion",0,"departureDate",today.toString()),409);
        request("POST","/admin/users/"+admin+"/departure",adminToken,fields("expectedVersion",0,"departureDate",today.toString()),409);
        assertEquals(0,db.rows("SELECT * FROM personnel_change WHERE enterprise_id=? AND user_id=?",enterprise,lead).size());
    }

    @Test
    void employeeCanTransferAcrossTeamsAndBack() throws Exception {
        String webTeam=createOrg("Web team", "TEAM", department);
        String webLead=createUser("web-lead",webTeam,manager,List.of("TEAM_LEAD"));
        var before=user(employee);
        String hash=str(db.entity("app_user",enterprise,employee),"password_hash");
        var changed=request("POST","/admin/users/"+employee+"/job-change",adminToken,
            fields("expectedVersion",0,"jobTitle","Web开发","orgUnitId",webTeam,
                "supervisorUserId",webLead,"roles",List.of("EMPLOYEE")),200);
        assertEquals(webTeam,changed.get("orgUnitId"));
        assertEquals(webLead,changed.get("supervisorUserId"));
        assertEquals(before.get("loginName"),changed.get("loginName"));
        assertEquals(before.get("idNumber"),changed.get("idNumber"));
        assertEquals(hash,str(db.entity("app_user",enterprise,employee),"password_hash"));
        request("GET","/me",employeeToken,null,401);
        var returned=request("POST","/admin/users/"+employee+"/job-change",adminToken,
            fields("expectedVersion",1,"jobTitle","Android开发","orgUnitId",team,
                "supervisorUserId",lead,"roles",List.of("EMPLOYEE")),200);
        assertEquals(team,returned.get("orgUnitId"));
        assertEquals(2,db.rows("SELECT * FROM personnel_change WHERE enterprise_id=? AND user_id=?",enterprise,employee).size());
    }

    @Test
    void accountIdentifierSelectsTenantAndLegacyLoginRemainsSupported() throws Exception {
        var result = request("POST", "/auth/login", null,
                fields("accountIdentifier", "admin@" + domain, "password", PASSWORD), 200);
        assertNotNull(result.get("accessToken"));
        request("POST", "/auth/login", null,
                fields("accountIdentifier", "admin@unknown-domain", "password", PASSWORD), 401);
        request("POST", "/auth/login", null,
                fields("enterpriseDomain", domain, "loginName", "admin", "password", PASSWORD), 200);
    }

    @Test void customerServiceWorkspaceGrantsIdempotencyAndMixedTimeline() throws Exception {
        var customer=request("POST","/crm/customers",founderToken,fields("name","Service Case","customerType","PERSONAL","source","MALL","sourceCustomerId","service-case","details",fields("phone", "13800000000", "mallRecords",List.of(fields("下单时间","2026-01-01 12:00:00","商品信息","Secret product","订单编号","0001","订单金额","199")))),201);
        String path="/crm/customers/"+customer.get("id");
        request("PATCH",path+"/owner",founderToken,fields("expectedVersion",0,"ownerUserId",employee,"visibleFields",List.of("records:followups","records:entitlements")),200);
        var context=request("GET",path+"/service-context",employeeToken,null,200);
        assertEquals(false,context.get("canManage")); assertEquals(List.of(),context.get("people"));
        request("POST",path+"/activities",employeeToken,fields("activityType","SALON","title","Salon attendance","occurredOn","2026-01-02","note","Attended"),403);
        var follow=fields("requestId",UUID.randomUUID().toString(),"occurredAt","2026-01-03T10:00:00+08:00","method","PHONE","content","Contacted customer","feedback","Will attend","outcome","Confirmed","nextContactAt","2027-01-01T10:00:00+08:00");
        var saved=request("POST",path+"/followups",employeeToken,follow,201);
        assertEquals(employee,saved.get("executorUserId"));assertEquals(employee,saved.get("recorderUserId"));
        assertEquals(saved.get("id"),request("POST",path+"/followups",employeeToken,follow,201).get("id"));
        assertEquals(1,items(request("GET",path+"/followups",employeeToken,null,200)).size());
        var changed=new LinkedHashMap<>(follow);changed.put("content","Changed");request("POST",path+"/followups",employeeToken,changed,409);
        changed.put("requestId",UUID.randomUUID().toString());changed.put("executorUserId",peer);request("POST",path+"/followups",employeeToken,changed,403);
        changed.remove("executorUserId");changed.put("occurredAt","2099-01-01T10:00:00+08:00");request("POST",path+"/followups",employeeToken,changed,422);
        var entitlement=request("POST",path+"/entitlements",adminToken,fields("kind","BENEFIT","title","Private dining","note","Registration only"),201);
        String uses=path+"/entitlements/"+entitlement.get("id")+"/uses";
        var use=fields("requestId",UUID.randomUUID().toString(),"occurredAt","2026-01-04T11:00:00+08:00","result","COMPLETED","note","Provided service");
        var used=request("POST",uses,employeeToken,use,201);assertEquals(used.get("id"),request("POST",uses,employeeToken,use,201).get("id"));
        assertEquals(1,items(request("GET",uses,employeeToken,null,200)).size());
        assertEquals(2,items(request("GET",path+"/timeline",employeeToken,null,200)).size());
        var all=items(request("GET",path+"/timeline",adminToken,null,200));assertEquals(3,all.size());assertEquals("SERVICE",all.getFirst().get("type"));assertEquals("ORDER",all.getLast().get("type"));
        var first=request("GET",path+"/timeline?limit=1",adminToken,null,200);String cursor=str(first,"nextCursor");assertNotNull(cursor);
        assertNotEquals(items(first).getFirst().get("id"),items(request("GET",path+"/timeline?limit=1&cursor="+cursor,adminToken,null,200)).getFirst().get("id"));
        request("GET",path+"/timeline?type=FOLLOWUP&cursor="+cursor,adminToken,null,422);
        assertEquals(1,items(request("GET",path+"/timeline?type=FOLLOWUP",adminToken,null,200)).size());
        assertEquals(saved.get("id"),request("GET",path+"/service-records/FOLLOWUP/"+saved.get("id"),employeeToken,null,200).get("id"));
        request("GET",path+"/service-records/FOLLOWUP/"+saved.get("id"),peerToken,null,404);
        request("PATCH",path+"/owner",founderToken,fields("expectedVersion",1,"ownerUserId",employee,"visibleFields",List.of("mall:下单时间")),200);
        var restricted=items(request("GET",path+"/timeline",employeeToken,null,200));assertEquals(1,restricted.size());assertEquals("商城订单",restricted.getFirst().get("title"));assertNull(restricted.getFirst().get("note"));
        var orderDetail=request("GET",path+"/service-records/ORDER/"+restricted.getFirst().get("recordId"),employeeToken,null,200);
        assertEquals(fields("下单时间","2026-01-01 12:00:00"),orderDetail.get("orderRecord"));
        request("GET",path+"/service-records/ORDER/999",employeeToken,null,404);
        request("GET",path+"/followups",employeeToken,null,403);request("POST",uses,employeeToken,use,403);
        request("PATCH",path+"/owner",founderToken,fields("expectedVersion",2,"ownerUserId",peer,"visibleFields",List.of("records:followups")),200);
        request("GET",path+"/timeline",employeeToken,null,404);request("POST",path+"/followups",employeeToken,follow,404);
        request("PATCH",path+"/owner",founderToken,fields("expectedVersion",3,"ownerUserId",null),200);
        request("GET",path+"/timeline",peerToken,null,404);
    }

    @Test void customerServiceReferencesCannotCrossCustomerOrEnterprise() throws Exception {
        var first=request("POST","/crm/customers",founderToken,fields("name","First","customerType","PERSONAL","source","MALL","sourceCustomerId","service-first", "details", fields("phone", "13800000000")),201);
        var second=request("POST","/crm/customers",founderToken,fields("name","Second","customerType","PERSONAL","source","MALL","sourceCustomerId","service-second", "details", fields("phone", "13800000001")),201);
        String a="/crm/customers/"+first.get("id"), b="/crm/customers/"+second.get("id");
        for(String path:List.of(a,b))request("PATCH",path+"/owner",founderToken,fields("expectedVersion",0,"ownerUserId",employee,"visibleFields",List.of("records:followups","records:entitlements")),200);
        String activity = historicalActivity(str(second,"id"),"VISIT","2026-01-01");
        var follow=fields("requestId",UUID.randomUUID().toString(),"occurredAt","2026-01-03T10:00:00Z","method","PHONE","content","Test","activityId",activity);
        request("POST",a+"/followups",employeeToken,follow,403);
        var entitlement=request("POST",b+"/entitlements",adminToken,fields("kind","SERVICE","title","Service"),201);
        var use=fields("requestId",UUID.randomUUID().toString(),"occurredAt","2026-01-03T10:00:00Z","result","COMPLETED");
        request("POST",a+"/entitlements/"+entitlement.get("id")+"/uses",employeeToken,use,404);
        follow.remove("activityId");request("POST",a+"/followups",founderToken,follow,403);request("POST",a+"/followups",adminToken,follow,403);var saved=request("POST",a+"/followups",employeeToken,follow,201);
        var foreignActor=new com.pandora6ix.backend.service.IdentityService.Actor(employee,UUID.randomUUID().toString(),null,Set.of("EMPLOYEE"),"fixture");
        var service=contractContext.getBean(com.pandora6ix.backend.service.CustomerServiceWorkspace.class);
        assertThrows(com.pandora6ix.backend.api.BusinessException.class,()->service.detail(foreignActor,str(first,"id"),"FOLLOWUP",str(saved,"id")));
        assertTrue(items(request("GET",a+"/timeline?type=SERVICE",adminToken,null,200)).isEmpty());
    }

    @Test void managersArrangeEmployeesExecuteAndDisabledRightsKeepHistory() throws Exception {
        var customer=request("POST","/crm/customers",founderToken,fields("name","Workflow","customerType","PERSONAL","source","OTHER","sourceCustomerId","workflow", "details", fields("phone", "13800000000")),201);
        String c="/crm/customers/"+customer.get("id");
        request("PATCH",c+"/owner",founderToken,fields("expectedVersion",0,"ownerUserId",employee,"visibleFields",List.of("records:followups","records:entitlements")),200);
        request("PATCH",c+"/owner",founderToken,fields("expectedVersion",1,"ownerUserId",admin,"visibleFields",List.of("records:followups")),422);
        var body=fields("requestId",UUID.randomUUID().toString(),"dueAt","2027-01-01T10:00:00+08:00","instruction","Call member","executorUserId",employee);
        request("POST",c+"/contact-plans",employeeToken,body,403);
        var plan=request("POST",c+"/contact-plans",adminToken,body,201);
        assertEquals(plan.get("id"),request("POST",c+"/contact-plans",adminToken,body,201).get("id"));
        assertEquals(1,items(request("GET","/crm/my-contact-plans",employeeToken,null,200)).size());
        assertEquals(plan.get("id"),request("GET",c+"/service-records/PLAN/"+plan.get("id"),adminToken,null,200).get("id"));
        request("GET",c+"/service-records/PLAN/"+plan.get("id"),peerToken,null,404);
        var follow=fields("requestId",UUID.randomUUID().toString(),"occurredAt","2026-01-03T10:00:00Z","method","PHONE","content","Contacted","contactPlanId",plan.get("id"));
        request("POST",c+"/followups",adminToken,follow,403);
        request("POST",c+"/activities",adminToken,fields("activityType","VISIT","title","Visit","occurredOn","2026-01-01"),403);
        var pendingContext=request("GET",c+"/service-context",adminToken,null,200);assertNotNull(pendingContext.get("nextContactAt"));
        var noPlan=new LinkedHashMap<>(follow);noPlan.remove("contactPlanId");request("POST",c+"/followups",employeeToken,noPlan,201);
        assertNotNull(request("GET",c+"/service-context",adminToken,null,200).get("nextContactAt"));
        follow.put("requestId",UUID.randomUUID().toString());var saved=request("POST",c+"/followups",employeeToken,follow,201);
        assertEquals(saved.get("id"),request("POST",c+"/followups",employeeToken,follow,201).get("id"));
        assertEquals("COMPLETED",items(request("GET",c+"/contact-plans",adminToken,null,200)).getFirst().get("status"));
        assertTrue(items(request("GET","/crm/my-contact-plans",employeeToken,null,200)).isEmpty());
        request("POST",c+"/contact-plans/"+plan.get("id")+"/cancel",adminToken,fields("expectedVersion",1),409);
        var entitlement=request("POST",c+"/entitlements",adminToken,fields("kind","BENEFIT","title","One service"),201);
        request("POST",c+"/entitlements",employeeToken,fields("kind","BENEFIT","title","Wrong"),403);
        String e=c+"/entitlements/"+entitlement.get("id");
        assertEquals(entitlement.get("id"),request("GET",c+"/service-records/ENTITLEMENT/"+entitlement.get("id"),employeeToken,null,200).get("id"));
        request("GET",c+"/service-records/ENTITLEMENT/"+entitlement.get("id"),peerToken,null,404);
        var use=fields("requestId",UUID.randomUUID().toString(),"occurredAt","2026-01-04T10:00:00Z","result","COMPLETED");
        request("POST",e+"/uses",adminToken,use,403);request("POST",e+"/uses",employeeToken,use,201);
        request("PATCH",e+"/enabled",employeeToken,fields("expectedVersion",0,"enabled",false),403);
        request("PATCH",e+"/enabled",adminToken,fields("expectedVersion",0,"enabled",false),200);
        assertEquals(1,items(request("GET",e+"/uses",employeeToken,null,200)).size());
        assertNotNull(request("POST",e+"/uses",employeeToken,use,201).get("id"));
        use.put("requestId",UUID.randomUUID().toString());request("POST",e+"/uses",employeeToken,use,422);
        request("GET","/admin/crm/records?type=FOLLOWUP",employeeToken,null,403);
        assertEquals(2,items(request("GET","/admin/crm/records?type=FOLLOWUP&customerId="+customer.get("id"),adminToken,null,200)).size());
        assertEquals(1,items(request("GET","/admin/crm/records?type=PLAN&status=COMPLETED",adminToken,null,200)).size());
        assertEquals(3,items(request("GET","/admin/crm/records?type=ALL",adminToken,null,200)).size());
        request("PATCH",c+"/owner",founderToken,fields("expectedVersion",1,"ownerUserId",peer,"visibleFields",List.of("records:followups")),200);
        request("GET",c+"/contact-plans",employeeToken,null,404);request("POST",c+"/followups",employeeToken,follow,404);
    }

    @Test void managementOrderIndexDuplicateHintsAndPlanVersions() throws Exception {
        var row=fields("rowNumber",2,"name","Duplicate hint","customerType","PERSONAL","source","OTHER","sourceCustomerId","index-test","details",fields("phone","13800000091","membershipNumber","MB-91","mallRecords",List.of(fields("订单编号","o-1","商品信息","Goods","下单时间","2026-01-01 12:00:00"),fields("订单编号","o-2","商品信息","Undated"))));
        var customer=new LinkedHashMap<>(row);customer.remove("rowNumber");var created=request("POST","/crm/customers",founderToken,customer,201);String c="/crm/customers/"+created.get("id");
        request("POST","/admin/crm/customer-imports/check",employeeToken,fields("rows",List.of(row)),403);
        var check=request("POST","/admin/crm/customer-imports/check",adminToken,fields("rows",List.of(row)),409);
        assertTrue(str(check,"message").contains("手机号"));
        assertEquals(2,items(request("GET","/admin/crm/records?type=ORDER",adminToken,null,200)).size());
        assertEquals(1,items(request("GET","/admin/crm/records?type=ALL",adminToken,null,200)).size());
        var first=request("GET","/admin/crm/records?type=ORDER&limit=1",adminToken,null,200);assertNotNull(first.get("nextCursor"));
        request("GET","/admin/crm/records?type=ORDER&keyword=other&cursor="+first.get("nextCursor"),adminToken,null,422);
        assertTrue(items(request("GET","/admin/crm/records?type=ORDER&executorUserId="+employee,adminToken,null,200)).isEmpty());
        request("PATCH",c,adminToken,fields("expectedVersion",0,"name","Edited profile","customerType","PERSONAL","details",fields("phone","13800000091")),200);
        assertEquals(2,items(request("GET","/admin/crm/records?type=ORDER",adminToken,null,200)).size());
        assertTrue(json.writeValueAsString(request("GET",c,adminToken,null,200)).contains("o-1"));
        request("PATCH",c+"/owner",founderToken,fields("expectedVersion",1,"ownerUserId",employee,"visibleFields",List.of("records:followups")),200);
        var plan=request("POST",c+"/contact-plans",adminToken,fields("dueAt","2026-01-01T10:00:00+08:00","instruction","Old due","executorUserId",employee),201);
        assertEquals(1,items(request("GET","/admin/crm/records?type=PLAN&status=OVERDUE",adminToken,null,200)).size());
        String endpoint=c+"/contact-plans/"+plan.get("id");
        var edit=fields("expectedVersion",0,"dueAt","2027-01-01T10:00:00+08:00","instruction","New due","executorUserId",employee);
        request("PATCH",endpoint,adminToken,edit,200);request("PATCH",endpoint,adminToken,edit,409);
        request("POST",endpoint+"/cancel",adminToken,fields("expectedVersion",0),409);request("POST",endpoint+"/cancel",adminToken,fields("expectedVersion",1),200);
        assertTrue(items(request("GET","/crm/my-contact-plans",employeeToken,null,200)).isEmpty());
    }

    @Test void customerTimelineBoardPagesCustomersAndScopesMonthEvents() throws Exception {
        var customer=request("POST","/crm/customers",founderToken,fields("name","Board member","customerType","PERSONAL","source","OTHER","sourceCustomerId","board-member","details",fields("phone", "13800000000", "mallRecords",List.of(fields("订单编号","board-1","商品信息","January order","下单时间","2026-01-02 10:00:00"),fields("订单编号","board-2","商品信息","February order","下单时间","2026-02-01 10:00:00")))),201);
        request("POST","/crm/customers",founderToken,fields("name","Empty member","customerType","PERSONAL","source","OTHER","sourceCustomerId","empty-board", "details", fields("phone", "13800000001")),201);
        request("GET","/admin/crm/customer-timeline?month=2026-01",employeeToken,null,403);
        request("GET","/admin/crm/customer-timeline?month=invalid",adminToken,null,422);
        var page=request("GET","/admin/crm/customer-timeline?month=2026-01&limit=1",adminToken,null,200);
        assertEquals(1,items(page).size());assertEquals(customer.get("id"),items(page).getFirst().get("id"));
        assertEquals(1,((List<?>)page.get("events")).size());assertNotNull(page.get("nextCursor"));
        var second=request("GET","/admin/crm/customer-timeline?month=2026-01&limit=1&cursor="+page.get("nextCursor"),adminToken,null,200);
        assertEquals("Empty member",items(second).getFirst().get("name"));assertTrue(((List<?>)second.get("events")).isEmpty());
        request("GET","/admin/crm/customer-timeline?month=2026-02&cursor="+page.get("nextCursor"),adminToken,null,422);
        var filtered=request("GET","/admin/crm/customer-timeline?month=2026-01&type=FOLLOWUP",adminToken,null,200);
        assertEquals(2,items(filtered).size());assertTrue(((List<?>)filtered.get("events")).isEmpty());
        var empty=request("GET","/admin/crm/customer-timeline?month=2026-01&keyword=no-match",adminToken,null,200);assertTrue(items(empty).isEmpty());
        for(int i=0;i<105;i++)db.update("INSERT INTO crm_customer_followup(id,enterprise_id,customer_id,request_id,fingerprint,occurred_at,method,content,executor_user_id,executor_name,recorder_user_id) VALUES(?,?,?,?,?,?,?,?,?,?,?)",UUID.randomUUID().toString(),enterprise,customer.get("id"),UUID.randomUUID().toString(),"fixture",OffsetDateTime.parse("2026-01-03T10:00:00+08:00"),"PHONE","Board fixture",employee,"Employee",employee);
        var complete=request("GET","/admin/crm/customer-timeline?month=2026-01&type=FOLLOWUP&limit=1",adminToken,null,200);
        assertEquals(105,((List<?>)complete.get("events")).size());
        var foreignActor=new com.pandora6ix.backend.service.IdentityService.Actor(admin,UUID.randomUUID().toString(),null,Set.of("ADMIN"),"fixture");
        var foreign=contractContext.getBean(com.pandora6ix.backend.service.CrmManagementRecords.class).timeline(foreignActor,"2026-01","ALL",null,null,null,20);
        assertTrue(items(foreign).isEmpty());assertTrue(((List<?>)foreign.get("events")).isEmpty());


    }

    private String session(String user) {
        String token = UUID.randomUUID().toString();
        db.update(
                "INSERT INTO auth_session(token_hash,enterprise_id,user_id,expires_at)"
                        + " VALUES(?,?,?,?)",
                com.pandora6ix.backend.service.IdentityService.hash(token),
                enterprise,
                user,
                OffsetDateTime.now(ZoneOffset.UTC).plusHours(1));
        return token;
    }

    @Test
    void mallCustomerGrantsAreScopedRevocableAndSeparateFromRecording() throws Exception {
        var profile = fields("rowNumber", 2, "name", "Member", "customerType", "PERSONAL", "source", "MALL", "sourceCustomerId", "mall-grants",
                "details", fields("phone", "13800000000", "email", "secret@example.test", "mallRecords", List.of(fields("用户名称", "Member", "手机号", "13800000000", "收货地址", "private", "订单金额", "99.00"))));
        profile.put("ownerUserId", employee);
        request("POST", "/admin/crm/customer-imports", founderToken, fields("rows", List.of(profile)), 422);
        profile.remove("ownerUserId");
        request("POST", "/admin/crm/customer-imports", founderToken, fields("rows", List.of(profile)), 201);
        var customer = items(request("GET", "/crm/customers", adminToken, null, 200)).getFirst();
        String path = "/crm/customers/" + customer.get("id");
        assertNull(customer.get("ownerUserId"));
        request("GET", path, employeeToken, null, 404);
        request("PATCH", path + "/owner", employeeToken, fields("expectedVersion", 0,"ownerUserId", employee), 403);
        request("PATCH", path + "/owner", founderToken, fields("expectedVersion", 0,"ownerUserId", employee,"visibleFields", List.of("mallRecords")), 422);
        request("PATCH", path + "/owner", founderToken, fields("expectedVersion", 0,"ownerUserId", employee,"visibleFields", List.of("phone","mall:收货地址"),"serviceInstruction","Deliver service"), 200);
        var partial = request("GET", path, employeeToken, null, 200);
        assertEquals(Set.of("id","name","ownerUserId","ownerName","ownerExpiresAt","visibleFields","serviceInstruction","details"), partial.keySet());
        var details = (Map<?,?>) partial.get("details");
        assertEquals(Set.of("phone","mallRecords"), details.keySet());
        assertEquals(List.of(Map.of("收货地址","private")), details.get("mallRecords"));
        assertFalse(items(request("GET", "/crm/customers", employeeToken, null, 200)).getFirst().containsKey("sourceCustomerId"));
        request("GET", path, peerToken, null, 404);
        request("GET", path + "/activities", employeeToken, null, 403);
        request("GET", path + "/entitlements", employeeToken, null, 403);
        request("PATCH", path + "/owner", founderToken, fields("expectedVersion", 0,"ownerUserId", peer), 409);
        request("PATCH", path + "/owner", founderToken, fields("expectedVersion", 1,"ownerUserId", null), 200);
        request("GET", path, employeeToken, null, 404);
        assertTrue(items(request("GET", "/crm/customers", employeeToken, null, 200)).isEmpty());
        assertTrue(((Map<?,?>) request("GET", path, founderToken, null, 200).get("details")).containsKey("email"));
    }

    @Test
    void customerFiltersAreCombinedAcrossPagesAndCannotProbeHiddenEmployeeFields() throws Exception {
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"));
        String route = "/crm/customers";
        var a = request("POST", route, founderToken, fields("name","Filter A","customerType","PERSONAL","source","MALL","sourceCustomerId","filter-a",
                "details",fields("phone", "13800000000", "membershipTier","Gold","membershipExpiresOn",today.plusDays(5).toString())),201);
        var b = request("POST", route, founderToken, fields("name","Filter B","customerType","PERSONAL","source","OFFLINE","sourceCustomerId","filter-b",
                "details",fields("phone", "13800000001", "membershipTier","Silver","membershipExpiresOn",today.minusDays(1).toString())),201);
        var c = request("POST", route, founderToken, fields("name","Filter C","customerType","PERSONAL","source","MALL","sourceCustomerId","filter-c",
                "details",fields("phone", "13800000002", "membershipTier","Gold")),201);
        request("PATCH",route+"/"+a.get("id")+"/owner",founderToken,fields("expectedVersion",0,"ownerUserId",employee),200);
        var combined = request("GET",route+"?customerType=PERSONAL&source=MALL&membershipExpiry=EXPIRING&assignment=ASSIGNED",adminToken,null,200);
        assertEquals(a.get("id"),items(combined).getFirst().get("id"));
        assertEquals(1,items(combined).size());
        assertEquals(List.of(),combined.get("membershipTiers"));
        assertEquals(b.get("id"),items(request("GET",route+"?membershipExpiry=EXPIRED&assignment=UNASSIGNED",founderToken,null,200)).getFirst().get("id"));
        assertEquals(c.get("id"),items(request("GET",route+"?membershipExpiry=NONE",adminToken,null,200)).getFirst().get("id"));
        assertEquals(1,items(request("GET",route+"?membershipExpiry=ACTIVE",adminToken,null,200)).size());
        var first = request("GET",route+"?limit=1",adminToken,null,200);
        String cursor = str(first,"nextCursor");assertNotNull(cursor);
        assertEquals(1,items(request("GET",route+"?limit=1&cursor="+cursor,adminToken,null,200)).size());
        request("GET",route+"?source=MALL&cursor="+cursor,adminToken,null,422);
        request("GET",route+"?source=UNKNOWN",adminToken,null,422);
        request("GET",route+"?membershipExpiry=UNKNOWN",adminToken,null,422);
        request("GET",route+"?membershipTier=Gold",employeeToken,null,403);
    }

    @Test
    void personalCustomerContractRejectsUnsupportedTypesAtomically() throws Exception {
        String path = "/crm/customers";
        var row = fields("name","New person","source","OTHER","sourceCustomerId","only-person",
                "details",fields("phone","13800000000"));
        var invalid = new java.util.LinkedHashMap<String,Object>(row);
        invalid.put("customerType","ENTERPRISE");
        request("POST",path,founderToken,invalid,422);
        invalid.put("rowNumber",3);
        var valid = new java.util.LinkedHashMap<String,Object>(row);
        valid.put("rowNumber",2);
        for (String suffix : List.of("", "/check"))
            request("POST","/admin/crm/customer-imports"+suffix,founderToken,fields("rows",List.of(valid,invalid)),422);
        request("GET",path+"?customerType=ENTERPRISE",founderToken,null,422);
        var created = request("POST",path,founderToken,row,201);
        assertEquals("PERSONAL",created.get("customerType"));
        assertNotNull(created.get("mallUserId"));
        String detail = path + "/" + str(created,"id");
        request("PATCH",detail,founderToken,fields("expectedVersion",0,"name","Rejected","customerType","ENTERPRISE"),422);
        assertEquals("Renamed",request("PATCH",detail,founderToken,fields("expectedVersion",0,"name","Renamed"),200).get("name"));
    }

    @Test
    void crmImportIsAtomicReadableAcrossClientsAndEnterpriseScoped() throws Exception {
        String imports = "/admin/crm/customer-imports";
        String customers = "/crm/customers";
        var first = fields("rowNumber", 2, "name", "Example member",
                "source", "MALL", "sourceCustomerId", " m-1023 ", "details", fields("phone", "13800000000"));
        var second = fields("rowNumber", 4, "name", "Example visitor", "customerType", "PERSONAL",
                "source", "OFFLINE", "sourceCustomerId", "B_0205", "details", fields("contactName", "Example contact",
                        "phone", "13800000001", "email", "example@example.test", "membershipNumber", "00025",
                        "membershipTier", "Annual", "membershipStatus", "ACTIVE", "membershipExpiresOn", "2028-02-29"));
        var initial = fields("rows", List.of(first, second));
        request("POST", imports, employeeToken, initial, 403);
        assertTrue(items(request("GET", customers, employeeToken, null, 200)).isEmpty());
        request("GET", customers, null, null, 401);
        var receipt = request("POST", imports, founderToken, initial, 201);
        assertEquals(2, receipt.get("importedCount"));
        var page = request("GET", customers + "?limit=1", founderToken, null, 200);
        assertEquals(1, items(page).size());
        String cursor = str(page, "nextCursor");
        assertNotNull(cursor);
        var otherPage = request("GET", customers + "?limit=1&cursor=" + cursor, founderToken, null, 200);
        assertNull(otherPage.get("nextCursor"));
        var member = java.util.stream.Stream.concat(items(page).stream(), items(otherPage).stream())
                .filter(row -> "MALL".equals(row.get("source"))).findFirst().orElseThrow();
        assertEquals("M-1023", member.get("sourceCustomerId"));
        String id = str(member, "id");
        var legacyDetail = new LinkedHashMap<>(request("GET", customers + "/" + id, adminToken, null, 200));
        var legacyFields = (Map<?, ?>) legacyDetail.remove("details");
        assertTrue(legacyFields.entrySet().stream().filter(entry -> !Set.of("mallRecords","phone","isMember").contains(entry.getKey())).allMatch(entry -> entry.getValue() == null));
        legacyDetail.remove("visibleFields");
        legacyDetail.remove("serviceInstruction");
        assertEquals(member, legacyDetail);
        var visitorCustomer = items(request("GET", customers + "?keyword=B_0205", founderToken, null, 200)).getFirst();
        assertFalse(visitorCustomer.containsKey("details"));
        String visitorCustomerPath = customers + "/" + str(visitorCustomer, "id");
        var importedDetails = (Map<?, ?>) request("GET", visitorCustomerPath, founderToken, null, 200).get("details");
        assertEquals("00025", importedDetails.get("membershipNumber"));
        assertEquals("2028-02-29", importedDetails.get("membershipExpiresOn"));
        assertEquals("example@example.test", importedDetails.get("email"));
        request("GET", visitorCustomerPath, employeeToken, null, 404);
        var rename = fields("expectedVersion", 0, "name", "Example updated visitor", "customerType", "PERSONAL");
        assertEquals(importedDetails, request("PATCH", visitorCustomerPath, founderToken, rename, 200).get("details"));
        request("GET", customers + "/" + id, managerToken, null, 404);
        var search = request("GET", customers + "?limit=1&keyword=EXAMPLE", founderToken, null, 200);
        String searchCursor = str(search, "nextCursor");
        assertNotNull(searchCursor);
        var searchNext = request("GET", customers + "?limit=1&keyword=example&cursor=" + searchCursor, founderToken, null, 200);
        assertEquals(1, items(searchNext).size());
        assertNull(searchNext.get("nextCursor"));
        request("GET", customers + "?limit=1&keyword=member&cursor=" + searchCursor, founderToken, null, 422);
        assertEquals(List.of(member), items(request("GET", customers + "?keyword=m-10", founderToken, null, 200)));
        assertEquals("B_0205", items(request("GET", customers + "?keyword=_", founderToken, null, 200)).getFirst().get("sourceCustomerId"));

        var newCustomer = fields("rowNumber", 8, "name", "Uncommitted customer", "customerType", "PERSONAL",
                "source", "MALL", "sourceCustomerId", "M-2046", "details", fields("phone", "13800000002"));
        var duplicate = request("POST", imports, founderToken, fields("rows", List.of(newCustomer, first)), 409);
        assertEquals("CRM_DUPLICATE_CUSTOMERS", duplicate.get("code"));
        assertEquals(2, items(fields("items", duplicate.get("fieldErrors"))).getFirst().get("rowNumber"));
        var invalid = new LinkedHashMap<>(newCustomer);
        invalid.put("details", fields("membershipExpiresOn", "2027-02-29"));
        var invalidBatch = request("POST", imports, founderToken, fields("rows", List.of(invalid)), 422);
        assertEquals(8, items(fields("items", invalidBatch.get("fieldErrors"))).getFirst().get("rowNumber"));
        assertEquals(2, items(request("GET", customers, adminToken, null, 200)).size());
        var audit = items(request("GET", "/admin/operation-logs?module=CRM&action=IMPORT", adminToken, null, 200));
        assertEquals(1, audit.size());
        assertEquals(receipt.get("batchId"), ((Map<?, ?>) audit.getFirst().get("object")).get("id"));

        var other = request("POST", "/admin/enterprise-initializations", null,
                fields("loginDomain", "crm-other-" + UUID.randomUUID(), "name", "Other", "businessTimezone", "Asia/Shanghai",
                        "adminLoginName", "admin", "adminPassword", PASSWORD, "adminDisplayName", "Other admin"),
                201, "X-Bootstrap-Token", "integration-tests-only-bootstrap");
        String otherAdmin = str(request("POST", "/auth/login", null,
                fields("accountIdentifier", "admin@" + other.get("loginDomain"), "password", PASSWORD), 200), "accessToken");
        request("GET", customers + "/" + id, otherAdmin, null, 404);
        assertTrue(items(request("GET", customers, otherAdmin, null, 200)).isEmpty());
        assertTrue(items(request("GET", customers + "?keyword=example", otherAdmin, null, 200)).isEmpty());
        request("POST", imports, otherAdmin, initial, 403);
        db.update("INSERT INTO user_role(enterprise_id,user_id,role_code) VALUES(?,?,'FOUNDER')",other.get("id"),other.get("adminUserId"));
        request("POST", imports, otherAdmin, initial, 201);
    }

    @Test
    void crmConcurrentImportsCommitExactlyOneWholeBatch() throws Exception {
        String imports = "/admin/crm/customer-imports";
        var shared = fields("rowNumber", 5, "name", "Shared customer", "customerType", "PERSONAL",
                "source", "MALL", "sourceCustomerId", "shared-01", "details", fields("phone", "13800000000"));
        var firstOnly = fields("rowNumber", 2, "name", "Customer A", "customerType", "PERSONAL",
                "source", "OFFLINE", "sourceCustomerId", "A-1", "details", fields("phone", "13800000001"));
        var secondOnly = fields("rowNumber", 3, "name", "Customer B", "customerType", "PERSONAL",
                "source", "OFFLINE", "sourceCustomerId", "B-1", "details", fields("phone", "13800000002"));
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        Result firstResult;
        Result secondResult;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                ready.countDown();
                start.await(10, TimeUnit.SECONDS);
                return raw("POST", imports, founderToken, fields("rows", List.of(firstOnly, shared)));
            });
            var second = executor.submit(() -> {
                ready.countDown();
                start.await(10, TimeUnit.SECONDS);
                return raw("POST", imports, founderToken, fields("rows", List.of(secondOnly, shared)));
            });
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            firstResult = first.get(20, TimeUnit.SECONDS);
            secondResult = second.get(20, TimeUnit.SECONDS);
        }
        assertEquals(List.of(201, 409), java.util.stream.Stream.of(firstResult, secondResult)
                .map(Result::status).sorted().toList());
        Result rejected = firstResult.status() == 409 ? firstResult : secondResult;
        var error = json.readTree(rejected.body()).path("error");
        assertEquals("CRM_DUPLICATE_CUSTOMERS", error.path("code").asText());
        assertEquals(5, error.path("fieldErrors").get(0).path("rowNumber").asInt());
        var stored = items(request("GET", "/crm/customers", founderToken, null, 200));
        assertEquals(2, stored.size());
        assertEquals(Set.of("SHARED-01", firstResult.status() == 201 ? "A-1" : "B-1"),
                stored.stream().map(row -> str(row, "sourceCustomerId")).collect(java.util.stream.Collectors.toSet()));
        assertEquals(1, items(request("GET", "/admin/operation-logs?module=CRM&action=IMPORT", adminToken, null, 200)).size());
    }

    @Test
    void crmAppMaintainsScopedProfilesActivitiesAndServiceStatus() throws Exception {
        String customers = "/crm/customers";
        var profile = fields("name", "Example customer", "customerType", "PERSONAL", "source", "MALL", "sourceCustomerId", "a-1", "details", fields("phone", "13800000000"));
        request("POST", customers, employeeToken, profile, 403);
        var created = request("POST", customers, founderToken, profile, 201);
        String customer = customers + "/" + str(created, "id");
        assertEquals(0, created.get("version"));
        assertEquals("A-1", created.get("sourceCustomerId"));
        assertEquals("CRM_DUPLICATE_CUSTOMERS", request("POST", customers, founderToken, profile, 409).get("code"));
        var importRow = new LinkedHashMap<>(profile);
        importRow.put("rowNumber", 2);
        assertEquals("CRM_DUPLICATE_CUSTOMERS", request("POST", "/admin/crm/customer-imports", founderToken,
                fields("rows", List.of(importRow)), 409).get("code"));

        var edit = fields("name", "Updated customer", "customerType", "PERSONAL", "expectedVersion", 0);
        request("PATCH", customer, managerToken, edit, 403);
        var edited = request("PATCH", customer, founderToken, edit, 200);
        assertEquals("A-1", edited.get("sourceCustomerId"));
        assertEquals("PERSONAL", edited.get("customerType"));
        assertEquals(1, edited.get("version"));
        assertEquals("VERSION_CONFLICT", request("PATCH", customer, founderToken, edit, 409).get("code"));
        assertEquals(edited, request("GET", customer, adminToken, null, 200));

        request("GET", customer+"/activities", employeeToken, null, 404);
        request("PATCH",customer+"/owner",founderToken,fields("expectedVersion",1,"ownerUserId",employee,"visibleFields",List.of("records:entitlements")),200);
        String activity = historicalActivity(str(created,"id"),"VISIT","2026-11-27");
        historicalActivity(str(created,"id"),"SALON","2026-11-28");
        request("POST", customer + "/activities", employeeToken,
                fields("activityType", "SALON", "title", "Salon", "occurredOn", "2026-11-28"), 403);
        var activities = request("GET", customer + "/activities?limit=1", founderToken, null, 200);
        assertEquals("SALON", items(activities).getFirst().get("activityType"));
        var previousActivity = request("GET", customer + "/activities?limit=1&cursor=" + activities.get("nextCursor"), founderToken, null, 200);
        assertEquals(activity, items(previousActivity).getFirst().get("id"));
        request("GET", customer + "/activities", peerToken, null, 404);

        var service = request("POST", customer + "/entitlements", founderToken,
                fields("kind", "SERVICE", "title", "Member service"), 201);
        assertEquals("PENDING", service.get("status"));
        assertNull(service.get("completedAt"));
        String status = customer + "/entitlements/" + str(service, "id") + "/status";
        var completion = fields("status", "COMPLETED", "expectedVersion", 0);
        var completed = request("PATCH", status, employeeToken, completion, 200);
        assertEquals(1, completed.get("version"));
        assertNotNull(completed.get("completedAt"));
        assertEquals("VERSION_CONFLICT", request("PATCH", status, employeeToken, completion, 409).get("code"));
        assertEquals(completed, request("PATCH", status, employeeToken, fields("status", "COMPLETED", "expectedVersion", 1), 200));
        var reopened = request("PATCH", status, employeeToken, fields("status", "PENDING", "expectedVersion", 1), 200);
        assertEquals(2, reopened.get("version"));
        assertNull(reopened.get("completedAt"));
        assertEquals(List.of(reopened), items(request("GET", customer + "/entitlements", adminToken, null, 200)));

        var otherCustomer = request("POST", customers, founderToken,
                fields("name", "Another customer", "customerType", "PERSONAL", "source", "MALL", "sourceCustomerId", "a-2", "details", fields("phone", "13800000001")), 201);
        request("PATCH", customers + "/" + str(otherCustomer, "id") + "/entitlements/" + str(service, "id") + "/status",
                employeeToken, fields("status", "COMPLETED", "expectedVersion", 2), 404);
        var otherCompany = request("POST", "/admin/enterprise-initializations", null,
                fields("loginDomain", "app-crm-" + UUID.randomUUID(), "name", "Other", "businessTimezone", "Asia/Shanghai",
                        "adminLoginName", "admin", "adminPassword", PASSWORD, "adminDisplayName", "Other admin"),
                201, "X-Bootstrap-Token", "integration-tests-only-bootstrap");
        String otherAdmin = str(request("POST", "/auth/login", null,
                fields("accountIdentifier", "admin@" + otherCompany.get("loginDomain"), "password", PASSWORD), 200), "accessToken");
        request("PATCH", customer, otherAdmin, edit, 404);
        request("GET", customer + "/activities", otherAdmin, null, 404);
        request("POST", customer + "/entitlements", otherAdmin, fields("kind", "BENEFIT", "title", "Other company request"), 404);
        request("PATCH", status, otherAdmin, fields("status", "COMPLETED", "expectedVersion", 2), 403);
    }

    @Test
    void employmentContractsGroupTeamMembersUnderTheirDepartmentAndKeepPermissions() throws Exception {
        String route = "/crm/contracts";
        var input = fields("employeeUserId", employee, "title", "Team contract", "startDate", today, "endDate", today.plusDays(10));
        var teamContract = existingContract(input);
        assertEquals(department, teamContract.get("departmentId"));
        input.put("employeeUserId", manager);
        input.put("title", "Direct department contract");
        input.put("endDate", today.plusDays(60));
        assertEquals(department, existingContract(input).get("departmentId"));
        input.put("employeeUserId", admin);
        input.put("title", "Unassigned contract");
        var initiallyUnassigned = existingContract(input);
        assertNull(initiallyUnassigned.get("departmentId"));

        var group = raw("GET", route + "?departmentId=" + department, adminToken, null);
        assertEquals(200, group.status());
        assertEquals(2, json.readTree(group.body()).path("data").size());
        var teamGroup = json.readTree(raw("GET", route + "?orgUnitId=" + team, adminToken, null).body()).path("data");
        assertEquals(1, teamGroup.size());
        assertEquals(team, teamGroup.get(0).path("orgUnitId").asString());
        assertEquals(teamContract.get("id"), teamGroup.get(0).path("id").asString());
        var directGroup = json.readTree(raw("GET", route + "?orgUnitId=" + department, adminToken, null).body()).path("data");
        assertEquals(1, directGroup.size());
        assertEquals("Direct department contract", directGroup.get(0).path("title").asString());
        var matching = raw("GET", route + "?departmentId=" + department + "&expiry=EXPIRING", adminToken, null);
        var matches = json.readTree(matching.body()).path("data");
        assertEquals(1, matches.size());
        assertEquals(teamContract.get("id"), matches.get(0).path("id").asString());
        var own = raw("GET", route + "?departmentId=" + department, employeeToken, null);
        assertEquals(1, json.readTree(own.body()).path("data").size());
        var unassigned = raw("GET", route + "?departmentId=unassigned", adminToken, null);
        assertEquals("Unassigned contract", json.readTree(unassigned.body()).path("data").get(0).path("title").asString());
        var nextPage = raw("GET", route + "?departmentId=" + department + "&offset=1", adminToken, null);
        assertEquals("Direct department contract", json.readTree(nextPage.body()).path("data").get(0).path("title").asString());

        String movedId = str(teamContract, "id");
        input.put("title", teamContract.get("title"));
        input.put("version", 0);
        request("PUT", route + "/" + movedId, adminToken, input, 422);
        assertEquals(employee, request("GET", route + "/" + movedId, adminToken, null, 200).get("employeeUserId"));
        input.remove("version");
        input.put("employeeUserId", founder);
        input.put("title", "Company contract");
        var companyContract = existingContract(input);
        assertEquals(root, companyContract.get("orgUnitId"));
        var companyGroup = json.readTree(raw("GET", route + "?orgUnitId=" + root + "&q=founder", adminToken, null).body()).path("data");
        assertEquals(1, companyGroup.size());
        assertEquals(companyContract.get("id"), companyGroup.get(0).path("id").asString());
    }

    @Test
    void creatingContractWithPdfCommitsBothAndRejectsInvalidFileAtomically() throws Exception {
        String route = "/crm/contracts";
        String path = "/api/v1" + route + "/with-attachment";
        var input = fields("employeeUserId", employee, "title", "Contract with PDF", "startDate", today, "endDate", today.plusDays(40));
        var metadata = new org.springframework.mock.web.MockMultipartFile("contract", "contract.json", "application/json", json.writeValueAsBytes(input));
        var invalid = new org.springframework.mock.web.MockMultipartFile("file", "wrong.pdf", "application/pdf", new byte[12]);
        var pdf = "%PDF-1.4\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        var file = new org.springframework.mock.web.MockMultipartFile("file", "agreement.pdf", "application/pdf", pdf);
        mvc.perform(MockMvcRequestBuilders.multipart(path).file(metadata).file(file).header("Authorization", "Bearer " + employeeToken))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        mvc.perform(MockMvcRequestBuilders.multipart(path).file(metadata).file(invalid).header("Authorization", "Bearer " + adminToken))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnprocessableContent());
        assertTrue(db.rows("SELECT id FROM crm_employment_contract WHERE enterprise_id=?", enterprise).isEmpty());
        assertTrue(db.rows("SELECT id FROM operation_log WHERE enterprise_id=? AND object_type='EMPLOYMENT_CONTRACT'", enterprise).isEmpty());

        mvc.perform(MockMvcRequestBuilders.multipart(path).file(metadata).file(file).header("Authorization", "Bearer " + adminToken))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnprocessableContent());
        request("POST", route, adminToken, input, 422);
        assertTrue(db.rows("SELECT id FROM crm_employment_contract WHERE enterprise_id=?", enterprise).isEmpty());
    }

    @Test
    void wordContractExtractionUploadAndDownloadKeepAuthorizationAndBytes() throws Exception {
        byte[] bytes;
        try (var document = new org.apache.poi.xwpf.usermodel.XWPFDocument();
             var out = new java.io.ByteArrayOutputStream()) {
            document.createParagraph().createRun().setText("劳务合同\n乙方承担的劳务内容、要求为：编制报告。");
            document.write(out);
            bytes = out.toByteArray();
        }
        var word = new org.springframework.mock.web.MockMultipartFile("file", "signed.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", bytes);
        String extract = "/api/v1/crm/contracts/extract-word";
        mvc.perform(MockMvcRequestBuilders.multipart(extract).file(word).header("Authorization", "Bearer " + employeeToken))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        var extracted = mvc.perform(MockMvcRequestBuilders.multipart(extract).file(word).header("Authorization", "Bearer " + adminToken))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn().getResponse();
        assertTrue(json.readTree(extracted.getContentAsString()).path("data").path("text").asString().contains("编制报告"));
        var input = fields("employeeUserId", employee, "title", "Word合同", "startDate", today, "endDate", today.plusYears(1));
        String id = str(existingContract(input), "id");
        mvc.perform(MockMvcRequestBuilders.multipart(org.springframework.http.HttpMethod.PUT, "/api/v1/crm/contracts/" + id + "/attachment")
                .file(word).param("version", "0").header("Authorization", "Bearer " + adminToken))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        var preview=request("GET","/employment-contracts/"+id+"/word-preview",employeeToken,null,200);
        assertTrue(str(preview,"html").contains("编制报告"));
        request("GET","/employment-contracts/"+id+"/word-preview",peerToken,null,404);
        request("GET","/employment-contracts/"+id+"/word-preview",null,null,401);
        var missing = existingContract(fields("employeeUserId", peer, "title", "附件待补齐", "signerName", "待入职签约人", "startDate", today, "endDate", today.plusYears(1)));
        var filtered = json.readTree(raw("GET", "/crm/contracts?q=附件待补齐&hasAttachment=false", adminToken, null).body()).path("data");
        assertEquals(1, filtered.size());
        assertEquals(missing.get("id"), filtered.get(0).path("id").asString());
        assertEquals(0, json.readTree(raw("GET", "/crm/contracts?q=附件待补齐&hasAttachment=true", adminToken, null).body()).path("data").size());
        assertEquals(1, json.readTree(raw("GET", "/crm/contracts?q=Word合同&hasAttachment=true", adminToken, null).body()).path("data").size());
        assertEquals(0, json.readTree(raw("GET", "/crm/contracts?q=Word合同&hasAttachment=false", adminToken, null).body()).path("data").size());
        assertEquals(0, json.readTree(raw("GET", "/crm/contracts?q=附件待补齐", employeeToken, null).body()).path("data").size());
        var downloaded = mvc.perform(MockMvcRequestBuilders.get("/api/v1/crm/contracts/" + id + "/attachment")
                .header("Authorization", "Bearer " + employeeToken)).andReturn().getResponse();
        assertEquals(200, downloaded.getStatus());
        assertEquals("application/vnd.openxmlformats-officedocument.wordprocessingml.document", downloaded.getContentType());
        assertArrayEquals(bytes, downloaded.getContentAsByteArray());
        mvc.perform(MockMvcRequestBuilders.get("/api/v1/crm/contracts/" + id + "/attachment")
                .header("Authorization", "Bearer " + peerToken))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNotFound());
    }

    @Test
    void personnelCreationWithContractRollsBackInvalidAttachmentAndFiltersByEmployee() throws Exception {
        var user = fields("loginName", "contract-new-hire", "password", PASSWORD, "displayName", "合同测试员工",
                "orgUnitId", team, "roles", List.of("EMPLOYEE"), "gender", "MALE",
                "idNumber", "000000199901011234", "phoneNumber", "00000991234", "jobTitle", "运营顾问");
        var terms = fields("title", "入职前已签劳务合同", "signerName", "合同测试员工",
                "startDate", today, "endDate", today.plusYears(1), "duties", "整理客户资料",
                "compensation", "每月报酬 5000.25 元", "monthlySalary", new java.math.BigDecimal("5000.25"));
        var userPart = new org.springframework.mock.web.MockMultipartFile("user", "", "application/json", json.writeValueAsBytes(user));
        var contractPart = new org.springframework.mock.web.MockMultipartFile("contract", "", "application/json", json.writeValueAsBytes(terms));
        String route = "/api/v1/admin/users/with-contract";
        var invalid = new org.springframework.mock.web.MockMultipartFile("file", "invalid.pdf", "application/pdf", new byte[]{1,2,3});
        mvc.perform(MockMvcRequestBuilders.multipart(route).file(userPart).file(contractPart).file(invalid)
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnprocessableEntity());
        assertTrue(db.rows("SELECT id FROM app_user WHERE enterprise_id=? AND login_name=?", enterprise, "contract-new-hire").isEmpty());
        var pdf = new org.springframework.mock.web.MockMultipartFile("file", "signed.pdf", "application/pdf",
                "%PDF-1.4\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        var response = mvc.perform(MockMvcRequestBuilders.multipart(route).file(userPart).file(contractPart).file(pdf)
                .header("Authorization", "Bearer " + adminToken))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated())
                .andReturn().getResponse();
        String userId = json.readTree(response.getContentAsString()).path("data").path("id").asString();
        var listed = json.readTree(raw("GET", "/crm/contracts?employeeUserId=" + userId, adminToken, null).body()).path("data");
        assertEquals(1, listed.size());
        assertEquals(userId, listed.get(0).path("employeeUserId").asString());
        assertEquals("运营顾问", listed.get(0).path("jobTitle").asString());
        assertEquals("运营顾问", json.readTree(response.getContentAsString()).path("data").path("jobTitle").asString());
        assertEquals("整理客户资料", listed.get(0).path("duties").asString());
        assertEquals("每月报酬 5000.25 元", listed.get(0).path("compensation").asString());
        assertEquals(5000.25, listed.get(0).path("monthlySalary").asDouble());
        String contractId = listed.get(0).path("id").asString();
        assertEquals(new java.math.BigDecimal("5000.25"), db.entity("crm_employment_contract", enterprise, contractId).get("monthly_salary"));
        assertEquals("signed.pdf", listed.get(0).path("attachmentName").asString());
        assertEquals(0, json.readTree(raw("GET", "/crm/contracts?employeeUserId=" + peer, adminToken, null).body()).path("data").size());
    }

    @Test
    void orphanContractsCannotBeCreatedOrLinkedByMaintenance() throws Exception {
        var input = fields("title", "Unlinked", "signerName", "Fixture", "startDate", today, "endDate", today.plusYears(1));
        request("POST", "/crm/contracts", adminToken, input, 422);
        var old = existingContract(input);
        input.put("employeeUserId", employee);
        input.put("version", 0);
        request("PUT", "/crm/contracts/" + old.get("id"), adminToken, input, 422);
        var file = new org.springframework.mock.web.MockMultipartFile("file", "orphan.pdf", "application/pdf",
                "%PDF-1.4\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        mvc.perform(MockMvcRequestBuilders.multipart(org.springframework.http.HttpMethod.PUT,
                        "/api/v1/crm/contracts/" + old.get("id") + "/attachment")
                .file(file).param("version", "0").header("Authorization", "Bearer " + adminToken))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnprocessableContent());
        assertNull(request("GET", "/crm/contracts/" + old.get("id"), adminToken, null, 200).get("employeeUserId"));
    }

    @Test
    void defaultWebEmploymentContractsKeepExpiryAndAttachmentsProtected() throws Exception {
        String route = "/crm/contracts";
        var input = fields("employeeUserId", employee, "title", "Fictional contract", "startDate", today.minusMonths(6),
                "endDate", today.plusDays(30), "notes", "Fictional confidential notes");
        request("POST", route, employeeToken, input, 403);
        var contract = existingContract(input);
        String path = route + "/" + str(contract, "id");
        assertEquals("EXPIRING", contract.get("expiry"));
        assertEquals(contract, request("GET", path, employeeToken, null, 200));
        request("GET", path, peerToken, null, 404);
        var filtered = raw("GET", route + "?expiry=EXPIRING", adminToken, null);
        assertEquals(200, filtered.status());
        assertEquals(1, json.readTree(filtered.body()).path("data").size());

        input.put("endDate", today.minusDays(1));
        input.put("version", 0);
        assertEquals("EXPIRED", request("PUT", path, adminToken, input, 200).get("expiry"));
        request("PUT", path, adminToken, input, 409);

        String attachment = "/api/v1" + path + "/attachment";
        var pdf = "%PDF-1.4\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        var file = new org.springframework.mock.web.MockMultipartFile("file", "fictional.pdf", "application/pdf", pdf);
        var upload = MockMvcRequestBuilders.multipart(org.springframework.http.HttpMethod.PUT, attachment);
        mvc.perform(upload.file(file).param("version", "1").header("Authorization", "Bearer " + adminToken)
                .header("X-Client-Source", "WEB"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
        var download = mvc.perform(MockMvcRequestBuilders.get(attachment).header("Authorization", "Bearer " + employeeToken))
                .andReturn().getResponse();
        assertEquals(200, download.getStatus());
        assertEquals("application/pdf", download.getContentType());
        assertArrayEquals(pdf, download.getContentAsByteArray());
        assertTrue(download.getHeader("Cache-Control").contains("no-store"));
        var denied = mvc.perform(MockMvcRequestBuilders.get(attachment).header("Authorization", "Bearer " + peerToken)).andReturn();
        assertEquals(404, denied.getResponse().getStatus());
        var logs = db.rows("SELECT after_values FROM operation_log WHERE object_id=?", contract.get("id"));
        assertEquals(3, logs.size());
        assertTrue(logs.stream().noneMatch(row -> str(row, "after_values").contains("Fictional")));
        request("POST", "/crm/customers", founderToken, fields("name", "Demo customer", "customerType", "PERSONAL",
                "source", "OTHER", "sourceCustomerId", "LOG-CUSTOMER-1", "details", fields("phone", "13800000000")), 201, "X-Client-Source", "WEB");
        String auditPath = "/admin/operation-logs";
        var contractLogs = items(request("GET", auditPath + "?module=CONTRACT_MANAGEMENT", adminToken, null, 200));
        assertEquals(Set.of("CREATE", "UPDATE", "UPLOAD_ATTACHMENT"), contractLogs.stream().map(row -> str(row, "action")).collect(java.util.stream.Collectors.toSet()));
        String logId = str(contractLogs.getFirst(), "id");
        assertEquals("CONTRACT_MANAGEMENT", request("GET", auditPath + "/" + logId, adminToken, null, 200).get("module"));
        var customerLogs = items(request("GET", auditPath + "?module=CUSTOMER_MANAGEMENT", adminToken, null, 200));
        assertEquals(1, customerLogs.size());
        assertEquals("CUSTOMER_MANAGEMENT", customerLogs.getFirst().get("module"));
        assertEquals(4, items(request("GET", auditPath + "?module=CRM", adminToken, null, 200)).size());

        input.put("version", 2);
        input.put("employeeUserId", peer);
        request("PUT", path, employeeToken, input, 403);
        var otherCompany = request("POST", "/admin/enterprise-initializations", null,
                fields("loginDomain", "contract-other-" + UUID.randomUUID(), "name", "Other", "businessTimezone", "Asia/Shanghai",
                        "adminLoginName", "admin", "adminPassword", PASSWORD, "adminDisplayName", "Other admin"),
                201, "X-Bootstrap-Token", "integration-tests-only-bootstrap");
        String foreignEmployee = str(otherCompany, "adminUserId");
        input.put("employeeUserId", foreignEmployee);
        request("PUT", path, adminToken, input, 422);
        input.put("employeeUserId", peer);
        request("PUT", path, adminToken, input, 422);
        assertEquals(employee, request("GET", path, employeeToken, null, 200).get("employeeUserId"));
        request("GET", path, peerToken, null, 404);
        assertArrayEquals(pdf, mvc.perform(MockMvcRequestBuilders.get(attachment).header("Authorization", "Bearer " + employeeToken))
                .andReturn().getResponse().getContentAsByteArray());
    }

    @Test
    void crmDepartmentGroupsSearchAndPageOnlyTheirCustomers() throws Exception {
        String customers = "/crm/customers";
        var profile = fields("name", "Mall Member", "customerType", "PERSONAL", "source", "MALL", "sourceCustomerId", "department-a",
                "details", fields("phone", "13800000000", "contactName", "Contact"));
        var first = request("POST", customers, founderToken, profile, 201);
        String id = str(first, "id"), update = customers + "/" + id + "/department";
        assertEquals(id, items(request("GET", customers + "?departmentId=unassigned", adminToken, null, 200)).getFirst().get("id"));
        request("PATCH", update, employeeToken, fields("expectedVersion", 0, "departmentId", department), 403);
        request("PATCH", update, adminToken, fields("expectedVersion", 0, "departmentId", team), 422);
        request("PATCH", update, adminToken, fields("expectedVersion", 0, "departmentId", root), 422);
        String anotherCompany = id(), anotherDepartment = id();
        db.update("INSERT INTO enterprise(id,login_domain,name) VALUES(?,?,?)", anotherCompany, anotherCompany, "Another company");
        db.update("INSERT INTO org_unit(id,enterprise_id,name,kind) VALUES(?,?,?,?)", anotherDepartment, anotherCompany, "Another department", "DEPARTMENT");
        request("PATCH", update, adminToken, fields("expectedVersion", 0, "departmentId", anotherDepartment), 422);
        assertTrue(items(request("GET", customers + "?departmentId=" + anotherDepartment, adminToken, null, 200)).isEmpty());
        var moved = request("PATCH", update, adminToken, fields("expectedVersion", 0, "departmentId", department), 200, "X-Client-Source", "WEB");
        assertEquals(department, moved.get("departmentId"));
        assertEquals(first.get("details"), moved.get("details"));
        request("PATCH", update, adminToken, fields("expectedVersion", 0, "departmentId", null), 409);

        profile.put("sourceCustomerId", "department-b");
        profile.put("departmentId", department);
        profile.put("details", fields("phone", "13800000001"));
        var second = request("POST", customers, founderToken, profile, 201);
        assertEquals(department, second.get("departmentId"));
        String group = customers + "?departmentId=" + department;
        var page = request("GET", group + "&limit=1", adminToken, null, 200);
        String cursor = str(page, "nextCursor");
        assertNotNull(cursor);
        var nextPage = request("GET", group + "&limit=1&cursor=" + cursor, adminToken, null, 200);
        assertEquals(Set.of(id, str(second, "id")), Set.of(items(page).getFirst().get("id"), items(nextPage).getFirst().get("id")));
        request("GET", customers + "?departmentId=unassigned&cursor=" + cursor, adminToken, null, 422);
        assertEquals(id, items(request("GET", group + "&keyword=department-a", adminToken, null, 200)).getFirst().get("id"));
        var cleared = request("PATCH", update, adminToken, fields("expectedVersion", 1, "departmentId", null), 200);
        assertNull(cleared.get("departmentId"));
        assertEquals(id, items(request("GET", customers + "?departmentId=unassigned", adminToken, null, 200)).getFirst().get("id"));
        assertEquals(2, items(request("GET", "/admin/operation-logs?module=CRM&action=UPDATE", adminToken, null, 200)).size());

        assertEquals(id, items(request("GET", customers + "?orgUnitId=unassigned", adminToken, null, 200)).getFirst().get("id"));
        assertEquals(team, request("PATCH", customers + "/" + id + "/owner", founderToken,
                fields("expectedVersion", 2, "ownerUserId", employee), 200).get("orgUnitId"));
        assertEquals(id, items(request("GET", customers + "?orgUnitId=" + team, adminToken, null, 200)).getFirst().get("id"));
        assertEquals(str(second, "id"), items(request("GET", customers + "?orgUnitId=" + department, adminToken, null, 200)).getFirst().get("id"));
        assertEquals(team, request("PATCH", update, adminToken, fields("expectedVersion", 3, "departmentId", department), 200).get("orgUnitId"));
        String separateDepartment = createOrg("Another internal department", "DEPARTMENT", root);
        assertEquals(separateDepartment, request("PATCH", update, adminToken,
                fields("expectedVersion", 4, "departmentId", separateDepartment), 200).get("orgUnitId"));
        assertTrue(items(request("GET", customers + "?orgUnitId=" + team, adminToken, null, 200)).isEmpty());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> request(
            String method, String path, String token, Object body, int expected, String... headers)
            throws Exception {
        // Existing allocation fixtures now explicitly supply a finite period. Negative tests send null.
        if(method.equals("PATCH") && path.endsWith("/owner") && body instanceof Map<?,?> command
                && command.get("ownerUserId")!=null && !command.containsKey("ownerExpiresAt")) {
            var finite=new LinkedHashMap<String,Object>((Map<String,Object>)command);
            finite.put("ownerExpiresAt",OffsetDateTime.now(ZoneOffset.UTC).plusDays(2).toString());
            body=finite;
        }
        var result = raw(method, path, token, body, headers);
        assertEquals(expected, result.status(), result.body());
        if (expected == 204) return Map.of();
        var parsed = json.readValue(result.body(), Map.class);
        assertNotNull(parsed.get("requestId"), result.body());
        return expected < 400
                ? (Map<String, Object>) parsed.get("data")
                : (Map<String, Object>) parsed.get("error");
    }

    /** 二进制响应（头像）：用 base64 承载字节，避免 String 转换破坏内容 */
    private Result rawBytes(String method, String path, String token) throws Exception {
        MockHttpServletRequestBuilder builder =
                MockMvcRequestBuilders.request(
                        org.springframework.http.HttpMethod.valueOf(method), "/api/v1" + path);
        if (token != null) builder.header("Authorization", "Bearer " + token);
        var response = mvc.perform(builder).andReturn().getResponse();
        return new Result(
                response.getStatus(),
                Base64.getEncoder().encodeToString(response.getContentAsByteArray()));
    }

    private record Result(int status, String body) {}

    private Result raw(String method, String path, String token, Object body, String... headers)
            throws Exception {
        MockHttpServletRequestBuilder builder =
                MockMvcRequestBuilders.request(
                                org.springframework.http.HttpMethod.valueOf(method),
                                "/api/v1" + path)
                        .contentType(MediaType.APPLICATION_JSON);
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (body != null) builder.content(json.writeValueAsString(body));
        for (int i = 0; i < headers.length; i += 2) builder.header(headers[i], headers[i + 1]);
        var response = mvc.perform(builder).andReturn().getResponse();
        return new Result(response.getStatus(), response.getContentAsString());
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> items(Map<String, Object> page) {
        return (List<Map<String, Object>>) page.get("items");
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> entries(Map<String, Object> journal) {
        return (List<Map<String, Object>>) journal.get("entries");
    }

    private Map<String, Object> journal(String token, LocalDate date, int count) throws Exception {
        List<Object> work = new ArrayList<>();
        for (int i = 0; i < count; i++)
            work.add(fields("clientEntryKey", "entry-" + i, "content", "Work content " + i));
        var created = request(
                "POST",
                "/work-logs",
                token,
                fields(
                        "workDate",
                        (date.isBefore(today.minusDays(2)) ? today : date).toString(),
                        "entries",
                        work,
                        "tagIds",
                        List.of(),
                        "primaryTagId",
                        null),
                201);
        if (date.isBefore(today.minusDays(2))) {
            db.update("UPDATE work_log SET work_date=? WHERE id=?", date, created.get("id"));
            return request("GET", "/work-logs/" + created.get("id"), token, null, 200);
        }
        return created;
    }

    private Map<String, Object> taskBody(
            String kind, List<String> recipients, List<String> tags, String primary) {
        return fields(
                "kind",
                kind,
                "title",
                "Task",
                "description",
                "Full task content",
                "priorityLevel",
                3,
                "timeKind",
                "ALL_DAY",
                "startDate",
                today.toString(),
                "endDate",
                today.toString(),
                "recipientIds",
                recipients,
                "tagIds",
                tags,
                "primaryTagId",
                primary);
    }

    private Map<String, Object> createTask(String token, String kind, List<String> recipients)
            throws Exception {
        return request("POST", "/tasks", token, taskBody(kind, recipients, List.of(), null), 201);
    }

    // Legacy fixture isolates execution tests at assignment version zero. New lifecycle tests
    // below exercise approval through the public API and use its advanced assignment versions.
    private void approved(String task) {
        db.update(
                "UPDATE task SET review_status='APPROVED' WHERE enterprise_id=? AND id=?",
                enterprise,
                task);
        db.update(
                "UPDATE task_assignment SET"
                        + " execution_status='ACTIVE',activated_at=CURRENT_TIMESTAMP WHERE"
                        + " enterprise_id=? AND task_id=?",
                enterprise,
                task);
        db.update(
                "UPDATE task_review SET decision='APPROVED' WHERE enterprise_id=? AND task_id=?",
                enterprise,
                task);
    }

    /** 个人任务完成后由审批人验收通过（完成审批规则：执行人即发起人时由任务审批人验收） */
    private void acceptCompletion(String task, String reviewerToken) throws Exception {
        String requestId =
                str(
                        db.one(
                                "SELECT r.id FROM task_completion_request r JOIN task_assignment s"
                                        + " ON s.enterprise_id=r.enterprise_id AND s.id=r.assignment_id"
                                        + " WHERE r.enterprise_id=? AND s.task_id=? AND r.decision='PENDING'",
                                enterprise,
                                task),
                        "id");
        request(
                "POST",
                "/task-completion-requests/" + requestId + "/decision",
                reviewerToken,
                fields("expectedVersion", 0, "decision", "ACCEPT"),
                200);
    }

    private String assignment(String task, String recipient) {
        return str(
                db.one(
                        "SELECT id FROM task_assignment WHERE enterprise_id=? AND task_id=? AND"
                                + " recipient_user_id=?",
                        enterprise,
                        task,
                        recipient),
                "id");
    }

    @Test
    void founderTaskCreationBypassesSupervisorApproval() throws Exception {
        var personal = createTask(founderToken, "PERSONAL", List.of());
        assertNull(personal.get("reviewId"));
        assertEquals("APPROVED", db.entity("task", enterprise, str(personal, "taskId")).get("review_status"));
        assertEquals("ACTIVE", db.rows("SELECT * FROM task_assignment WHERE enterprise_id=? AND task_id=?", enterprise, str(personal, "taskId")).getFirst().get("execution_status"));
        assertEquals(0, db.rows("SELECT * FROM task_review WHERE enterprise_id=? AND task_id=?", enterprise, str(personal, "taskId")).size());

        var delegated = createTask(founderToken, "DELEGATED", List.of(employee));
        assertNull(delegated.get("reviewId"));
        assertEquals("APPROVED", db.entity("task", enterprise, str(delegated, "taskId")).get("review_status"));
        assertEquals("ACTIVE", db.rows("SELECT * FROM task_assignment WHERE enterprise_id=? AND task_id=?", enterprise, str(delegated, "taskId")).getFirst().get("execution_status"));
    }

    private Map<String, Object> reviewDecision(
            String token, Map<String, Object> task, String decision) throws Exception {
        return request(
                "POST",
                "/task-reviews/" + task.get("reviewId") + "/decision",
                token,
                fields("expectedVersion", 0, "decision", decision, "comment", "Reviewed"),
                200);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> taskAssignments(Map<String, Object> task) {
        return (List<Map<String, Object>>) task.get("authorizedAssignments");
    }

    @Test
    void androidCapabilitiesReflectBusinessRolesWithoutGrantingAdminAuthority() throws Exception {
        var employeeProfile = request("GET", "/me", employeeToken, null, 200);
        var employeeCaps = (Map<?, ?>) employeeProfile.get("capabilities");
        assertEquals(true, employeeCaps.get("createPersonalTasks"));
        // 接收人范围放宽后，员工也具备派发能力（仍不可审批）
        assertEquals(true, employeeCaps.get("createDelegatedTasks"));
        assertEquals(false, employeeCaps.get("reviewTasks"));
        var managerCaps =
                (Map<?, ?>) request("GET", "/me", managerToken, null, 200).get("capabilities");
        assertEquals(true, managerCaps.get("createDelegatedTasks"));
        assertEquals(true, managerCaps.get("reviewTasks"));
        var adminCaps =
                (Map<?, ?>) request("GET", "/me", adminToken, null, 200).get("capabilities");
        assertEquals(false, adminCaps.get("createPersonalTasks"));
        assertEquals(false, adminCaps.get("reviewTasks"));
    }

    @Test
    void taskKindsAndSchedulesRemainUsableAfterPhysicalPoolConnectionsRetire() throws Exception {
        var actors = List.of(
                List.of(employeeToken, "PERSONAL", leadToken),
                List.of(managerToken, "PERSONAL", founderToken),
                List.of(managerToken, "DELEGATED", founderToken),
                List.of(founderToken, "PERSONAL", "AUTO"),
                List.of(founderToken, "DELEGATED", "AUTO"));
        for (var actor : actors) for (String schedule : List.of("ALL_DAY", "TIMED", "CROSS_DAY")) {
            ((com.zaxxer.hikari.HikariDataSource)dataSource).getHikariPoolMXBean().softEvictConnections();
            var recipients = actor.get(1).equals("PERSONAL") ? List.<String>of() : actor.get(0).equals(managerToken) ? List.of(manager, employee) : List.of(employee);
            var body = taskBody(actor.get(1), recipients, List.of(), null);
            if (!schedule.equals("ALL_DAY")) {
                body.put("timeKind", "TIMED");
                body.put("startTime", schedule.equals("CROSS_DAY") ? "23:00" : "09:00");
                body.put("endTime", schedule.equals("CROSS_DAY") ? "01:00" : "10:00");
                if (schedule.equals("CROSS_DAY")) body.put("endDate", today.plusDays(1).toString());
            }
            var task = request("POST", "/tasks", actor.get(0), body, 201);
            if (actor.get(2).equals("AUTO")) assertEquals("APPROVED", task.get("reviewStatus"));
            else {
                assertEquals("PENDING", task.get("reviewStatus"));
                var decided = reviewDecision(actor.get(2), task, "APPROVE");
                assertEquals("APPROVED", ((Map<?,?>)decided.get("review")).get("decision"));
            }
            var live = request("GET", "/tasks/" + task.get("id"), actor.get(0), null, 200);
            assertEquals("APPROVED", live.get("reviewStatus"));
        }
    }

    @Test
    void managerCanParticipateInDelegationWithoutWideningOtherRecipientScopes() throws Exception {
        var task = createTask(managerToken, "DELEGATED", List.of(manager, employee));
        assertEquals("PENDING", task.get("reviewStatus"));
        var patch = taskBody("DELEGATED", List.of(manager, employee), List.of(), null);
        patch.remove("kind"); patch.remove("recipientIds"); patch.put("expectedVersion", 0);
        patch.put("title", "Mixed delegation edited before approval");
        task = request("PATCH", "/tasks/" + task.get("id"), managerToken, patch, 200);
        var decision = reviewDecision(founderToken, task, "APPROVE");
        assertEquals("APPROVED", ((Map<?, ?>) decision.get("review")).get("decision"));
        var assigned = db.rows("SELECT * FROM task_assignment WHERE enterprise_id=? AND task_id=?", enterprise, task.get("id"));
        assertEquals(2, assigned.size());
        assertTrue(assigned.stream().allMatch(row -> "ACTIVE".equals(row.get("execution_status"))));
        // 员工也可派发、也可纯自派；派发给跨层级的在职业务用户（如创始人）同样允许
        request("POST", "/tasks", managerToken, taskBody("DELEGATED", List.of(manager), List.of(), null), 201);
        request("POST", "/tasks", managerToken, taskBody("DELEGATED", List.of(manager, founder), List.of(), null), 201);
        request("POST", "/tasks", employeeToken, taskBody("DELEGATED", List.of(employee, peer), List.of(), null), 201);
        db.update("UPDATE app_user SET status='DISABLED' WHERE id=?", peer);
        request("POST", "/tasks", managerToken, taskBody("DELEGATED", List.of(manager, peer), List.of(), null), 403);
    }

    @Test
    void realPersonalApprovalProgressAndCompletionUseReturnedRelationshipVersions()
            throws Exception {
        var task = createTask(employeeToken, "PERSONAL", List.of());
        String reviewId = str(task, "reviewId"), taskId = str(task, "id");
        assertEquals("PENDING", task.get("reviewStatus"));
        assertEquals(0, items(request("GET", "/tasks", employeeToken, null, 200)).size());
        var pending = request("GET", "/task-reviews/" + reviewId, leadToken, null, 200);
        assertEquals(List.of("APPROVE", "REJECT"), pending.get("allowedActions"));
        var decision = reviewDecision(leadToken, task, "APPROVE");
        var review = (Map<?, ?>) decision.get("review");
        assertEquals("APPROVED", review.get("decision"));
        assertEquals(lead, review.get("decidedByUserId"));
        assertEquals("Reviewed", review.get("decisionNote"));
        assertNotNull(review.get("decidedAt"));
        var live = request("GET", "/tasks/" + taskId, employeeToken, null, 200);
        assertEquals(reviewId, live.get("reviewId"));
        assertEquals(1, ((Number) live.get("version")).intValue());
        var relation = taskAssignments(live).getFirst();
        assertEquals("ACTIVE", relation.get("executionStatus"));
        assertNotNull(relation.get("activatedAt"));
        assertEquals(
                List.of("UPDATE_PROGRESS", "COMPLETE_PERSONAL"), relation.get("allowedActions"));
        String assignment = str(relation, "id");
        request(
                "POST",
                "/task-assignments/" + assignment + "/progress-records",
                employeeToken,
                fields("expectedVersion", 0, "progressPercent", 100),
                409);
        var progress =
                request(
                        "POST",
                        "/task-assignments/" + assignment + "/progress-records",
                        employeeToken,
                        fields("expectedVersion", relation.get("version"), "progressPercent", 100),
                        201);
        assertEquals("ACTIVE", ((Map<?, ?>) progress.get("assignment")).get("executionStatus"));
        assertEquals(
                0,
                ((Number) request("GET", "/statistics", employeeToken, null, 200).get("completed"))
                        .intValue());
        var complete =
                request(
                        "POST",
                        "/tasks/" + taskId + "/complete",
                        employeeToken,
                        fields(
                                "expectedAssignmentVersion",
                                ((Map<?, ?>) progress.get("assignment")).get("version")),
                        200);
        // 个人任务完成需审批人验收：先进入待验收，审批人通过后才计入完成
        assertEquals("AWAITING_ACCEPTANCE", complete.get("executionStatus"));
        assertEquals(
                0,
                ((Number) request("GET", "/statistics", employeeToken, null, 200).get("completed"))
                        .intValue());
        acceptCompletion(taskId, leadToken);
        assertEquals(
                1,
                ((Number) request("GET", "/statistics", employeeToken, null, 200).get("completed"))
                        .intValue());
    }

    @Test
    void realDelegatedApprovalAndAcceptanceCompleteAllRecipients()
            throws Exception {
        var task = createTask(leadToken, "DELEGATED", List.of(employee, peer));
        String id = str(task, "id");
        reviewDecision(managerToken, task, "APPROVE");
        var forEmployee = request("GET", "/tasks/" + id, employeeToken, null, 200);
        var assignments = taskAssignments(forEmployee);
        assertEquals(2, assignments.size());
        var assignment = assignments.stream()
                .filter(row -> employee.equals(str(row, "recipientUserId")))
                .findFirst()
                .orElseThrow();
        assertEquals(
                List.of("UPDATE_PROGRESS", "REQUEST_COMPLETION"), assignment.get("allowedActions"));
        var requested =
                request(
                        "POST",
                        "/task-assignments/" + assignment.get("id") + "/completion-requests",
                        employeeToken,
                        fields("expectedVersion", assignment.get("version")),
                        201);
        String requestId = (String) ((Map<?, ?>) requested.get("request")).get("id");
        var creatorView = request("GET", "/tasks/" + id, leadToken, null, 200);
        for (var relation : taskAssignments(creatorView)) {
            assertEquals(
                    List.of("DECIDE_COMPLETION"),
                    relation.get("allowedActions"));
        }
        request(
                "POST",
                "/task-completion-requests/" + requestId + "/decision",
                managerToken,
                fields("expectedVersion", 0, "decision", "ACCEPT"),
                404);
        var completion =
                request(
                        "POST",
                        "/task-completion-requests/" + requestId + "/decision",
                        leadToken,
                        fields("expectedVersion", 0, "decision", "ACCEPT"),
                        200);
        assertEquals(
                "CREATOR_ACCEPTANCE",
                ((Map<?, ?>) completion.get("assignment")).get("completionSource"));
        var forPeer = request("GET", "/tasks/" + id, peerToken, null, 200);
        assertEquals("COMPLETED", taskAssignments(forPeer).getFirst().get("executionStatus"));
        assertEquals(
                List.of(),
                taskAssignments(forPeer).getFirst().get("allowedActions"));
    }

    @Test
    void reviewRejectionRetainsAuditButNeverActivatesRecipients() throws Exception {
        var task = createTask(leadToken, "DELEGATED", List.of(employee, peer));
        assertEquals(1, request("GET", "/task-reviews/pending-count", managerToken, null, 200).get("count"));
        var result = reviewDecision(managerToken, task, "REJECT");
        assertEquals(0, request("GET", "/task-reviews/pending-count", managerToken, null, 200).get("count"));
        assertEquals("REJECTED", ((Map<?, ?>) result.get("review")).get("decision"));
        var creatorView = request("GET", "/tasks/" + task.get("id"), leadToken, null, 200);
        assertEquals("REJECTED", creatorView.get("reviewStatus"));
        assertTrue(
                taskAssignments(creatorView).stream()
                        .allMatch(
                                x ->
                                        "PENDING_APPROVAL".equals(x.get("executionStatus"))
                                                && x.get("activatedAt") == null));
        assertEquals(0, items(request("GET", "/tasks", employeeToken, null, 200)).size());
        assertEquals(0, items(request("GET", "/task-reviews", managerToken, null, 200)).size());
        var history = items(request("GET", "/task-reviews?scope=created", leadToken, null, 200));
        assertEquals("Reviewed", history.getFirst().get("decisionNote"));
        request(
                "POST",
                "/task-reviews/" + task.get("reviewId") + "/decision",
                managerToken,
                fields("expectedVersion", 1, "decision", "APPROVE"),
                409);
    }

    @Test
    void reviewSnapshotsStayImmutableAndSupersededAttemptsCannotDecide() throws Exception {
        var task = createTask(employeeToken, "PERSONAL", List.of());
        assertEquals(1, request("GET", "/task-reviews/pending-count", leadToken, null, 200).get("count"));
        String original = str(task, "reviewId");
        var patch = taskBody("PERSONAL", List.of(), List.of(), null);
        patch.remove("kind");
        patch.remove("recipientIds");
        patch.put("expectedVersion", 0);
        patch.put("title", "Revised task");
        var edited = request("PATCH", "/tasks/" + task.get("id"), employeeToken, patch, 200);
        String latest = str(edited, "reviewId");
        assertNotEquals(original, latest);
        var old = request("GET", "/task-reviews/" + original, leadToken, null, 200);
        assertEquals(false, old.get("isCurrent"));
        assertEquals(List.of(), old.get("allowedActions"));
        assertEquals("Task", ((Map<?, ?>) old.get("submittedSnapshot")).get("title"));
        var current = request("GET", "/task-reviews/" + latest, leadToken, null, 200);
        assertFalse(old.containsKey("previousSnapshot"));
        assertEquals(old.get("submittedSnapshot"), current.get("previousSnapshot"));
        assertEquals(old.get("recipients"), current.get("previousRecipients"));
        assertEquals("Revised task", ((Map<?, ?>) current.get("submittedSnapshot")).get("title"));
        assertEquals(
                List.of(employee),
                ((Map<?, ?>) current.get("submittedSnapshot")).get("recipientIds"));
        assertFalse(((Map<?, ?>) current.get("submittedSnapshot")).containsKey("allowedActions"));
        var queue = items(request("GET", "/task-reviews", leadToken, null, 200));
        assertEquals(List.of(latest), queue.stream().map(x -> x.get("id")).toList());
        assertEquals(current.get("previousSnapshot"), queue.getFirst().get("previousSnapshot"));
        assertEquals(queue.size(), request("GET", "/task-reviews/pending-count", leadToken, null, 200).get("count"));
        request(
                "POST",
                "/task-reviews/" + original + "/decision",
                leadToken,
                fields("expectedVersion", 0, "decision", "APPROVE"),
                409);
        reviewDecision(leadToken, edited, "APPROVE");
        assertEquals(0, request("GET", "/task-reviews/pending-count", leadToken, null, 200).get("count"));
        assertEquals(
                latest,
                request("GET", "/tasks/" + task.get("id"), employeeToken, null, 200)
                        .get("reviewId"));
        assertEquals(
                2,
                items(request("GET", "/task-reviews?scope=created", employeeToken, null, 200))
                        .size());
    }

    @Test
    void newReviewerCannotReadPreviousSubmission() throws Exception {
        var task = createTask(employeeToken, "PERSONAL", List.of());
        db.update("UPDATE app_user SET supervisor_user_id=? WHERE enterprise_id=? AND id=?",
                manager, enterprise, employee);
        var edited = request("PATCH", "/tasks/" + task.get("id"), employeeToken, revision(0, "Reassigned"), 200);
        String path = "/task-reviews/" + edited.get("reviewId");
        var current = request("GET", path, managerToken, null, 200);
        assertFalse(current.containsKey("previousSnapshot"));
        assertFalse(current.containsKey("previousRecipients"));
        assertTrue(request("GET", path, employeeToken, null, 200).containsKey("previousSnapshot"));
    }

    @Test
    void reviewReadsAndDecisionsAreRestrictedToDesignatedBusinessParticipants() throws Exception {
        var task = createTask(employeeToken, "PERSONAL", List.of());
        String path = "/task-reviews/" + task.get("reviewId");
        request("GET", path, employeeToken, null, 200);
        for (String unauthorized : List.of(adminToken, peerToken, managerToken)) {
            request("GET", path, unauthorized, null, 404);
            request(
                    "POST",
                    path + "/decision",
                    unauthorized,
                    fields("expectedVersion", 0, "decision", "APPROVE"),
                    404);
        }
        request(
                "POST",
                path + "/decision",
                employeeToken,
                fields("expectedVersion", 0, "decision", "APPROVE"),
                404);
        request("GET", "/task-reviews", employeeToken, null, 403);
        request("GET", "/task-reviews/pending-count", employeeToken, null, 403);
        request("GET", "/task-reviews/pending-count", adminToken, null, 403);
        request("GET", "/task-reviews?scope=invalid", leadToken, null, 422);
        request("POST", path + "/decision", leadToken, fields("decision", "APPROVE"), 422);
        request(
                "POST",
                path + "/decision",
                leadToken,
                fields("expectedVersion", 0, "decision", "ACCEPT"),
                422);
        request(
                "POST",
                path + "/decision",
                leadToken,
                fields("expectedVersion", 9, "decision", "APPROVE"),
                409);
    }

    @Test
    void changedSupervisorOrDisabledRecipientBlocksApprovalWithoutPartialWrites() throws Exception {
        var personal = createTask(employeeToken, "PERSONAL", List.of());
        db.update(
                "UPDATE app_user SET supervisor_user_id=? WHERE enterprise_id=? AND id=?",
                manager,
                enterprise,
                employee);
        var error =
                request(
                        "POST",
                        "/task-reviews/" + personal.get("reviewId") + "/decision",
                        leadToken,
                        fields("expectedVersion", 0, "decision", "APPROVE"),
                        409);
        assertEquals("REVIEW_CONTEXT_CHANGED", error.get("code"));
        assertEquals(
                List.of(),
                request("GET", "/task-reviews/" + personal.get("reviewId"), leadToken, null, 200)
                        .get("allowedActions"));
        var delegated = createTask(managerToken, "DELEGATED", List.of(employee, peer));
        db.update(
                "UPDATE app_user SET status='DISABLED' WHERE enterprise_id=? AND id=?",
                enterprise,
                peer);
        request(
                "POST",
                "/task-reviews/" + delegated.get("reviewId") + "/decision",
                founderToken,
                fields("expectedVersion", 0, "decision", "APPROVE"),
                409);
        assertEquals(
                "PENDING",
                db.entity("task", enterprise, str(delegated, "id")).get("review_status"));
        assertEquals(
                0,
                number(
                        db.entity("task_review", enterprise, str(delegated, "reviewId")),
                        "version"));
        assertTrue(
                taskAssignments(
                                request(
                                        "GET",
                                        "/tasks/" + delegated.get("id"),
                                        managerToken,
                                        null,
                                        200))
                        .stream()
                        .allMatch(x -> "PENDING_APPROVAL".equals(x.get("executionStatus"))));
    }

    @Test
    void reviewDecisionsAreIdempotentAndRejectChangedCommands() throws Exception {
        var task = createTask(employeeToken, "PERSONAL", List.of());
        String path = "/task-reviews/" + task.get("reviewId") + "/decision";
        var body = fields("expectedVersion", 0, "decision", "APPROVE", "comment", "Original");
        var first = request("POST", path, leadToken, body, 200, "Idempotency-Key", "review-retry");
        assertEquals(
                first,
                request("POST", path, leadToken, body, 200, "Idempotency-Key", "review-retry"));
        body.put("decision", "REJECT");
        var error = request("POST", path, leadToken, body, 409, "Idempotency-Key", "review-retry");
        assertEquals("IDEMPOTENCY_CONFLICT", error.get("code"));
        assertEquals(
                1, number(db.entity("task_review", enterprise, str(task, "reviewId")), "version"));
        assertEquals(
                1,
                number(
                        db.entity(
                                "task_assignment",
                                enterprise,
                                assignment(str(task, "id"), employee)),
                        "version"));
    }

    @Test
    void reviewPaginationIsCompleteAndBoundToActorAndScope() throws Exception {
        for (int i = 0; i < 3; i++) createTask(employeeToken, "PERSONAL", List.of());
        var first = request("GET", "/task-reviews?limit=1", leadToken, null, 200);
        String cursor = str(first, "nextCursor");
        assertNotNull(cursor);
        var second = request("GET", "/task-reviews?limit=1&cursor=" + cursor, leadToken, null, 200);
        var third =
                request(
                        "GET",
                        "/task-reviews?limit=1&cursor=" + second.get("nextCursor"),
                        leadToken,
                        null,
                        200);
        assertEquals(
                3,
                new HashSet<>(
                                List.of(
                                        items(first).getFirst().get("id"),
                                        items(second).getFirst().get("id"),
                                        items(third).getFirst().get("id")))
                        .size());
        assertNull(third.get("nextCursor"));
        request("GET", "/task-reviews?scope=created&cursor=" + cursor, leadToken, null, 422);
        request("GET", "/task-reviews?cursor=" + cursor, managerToken, null, 422);
        assertEquals(0, items(request("GET", "/task-reviews", managerToken, null, 200)).size());
    }

    @Test
    void concurrentReviewDecisionsPersistExactlyOneTransition() throws Exception {
        var task = createTask(employeeToken, "PERSONAL", List.of());
        String path = "/task-reviews/" + task.get("reviewId") + "/decision";
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var approve =
                    executor.submit(
                            () -> {
                                start.await();
                                return raw(
                                        "POST",
                                        path,
                                        leadToken,
                                        fields("expectedVersion", 0, "decision", "APPROVE"));
                            });
            var reject =
                    executor.submit(
                            () -> {
                                start.await();
                                return raw(
                                        "POST",
                                        path,
                                        leadToken,
                                        fields("expectedVersion", 0, "decision", "REJECT"));
                            });
            start.countDown();
            var responses =
                    List.of(approve.get(15, TimeUnit.SECONDS), reject.get(15, TimeUnit.SECONDS));
            assertEquals(
                    List.of(200, 409), responses.stream().map(Result::status).sorted().toList());
            var decided = db.entity("task_review", enterprise, str(task, "reviewId"));
            assertEquals(1, number(decided, "version"));
            var relation =
                    db.entity("task_assignment", enterprise, assignment(str(task, "id"), employee));
            assertEquals(
                    "APPROVED".equals(decided.get("decision")) ? "ACTIVE" : "PENDING_APPROVAL",
                    relation.get("execution_status"));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void simultaneousPendingEditAndApprovalCannotApproveSupersededContent() throws Exception {
        var task = createTask(employeeToken, "PERSONAL", List.of());
        String taskId = str(task, "id"), reviewId = str(task, "reviewId");
        var patch = taskBody("PERSONAL", List.of(), List.of(), null);
        patch.remove("kind");
        patch.remove("recipientIds");
        patch.put("expectedVersion", 0);
        patch.put("title", "Concurrent edit");
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var edit =
                    executor.submit(
                            () -> {
                                start.await();
                                return raw("PATCH", "/tasks/" + taskId, employeeToken, patch);
                            });
            var decision =
                    executor.submit(
                            () -> {
                                start.await();
                                return raw(
                                        "POST",
                                        "/task-reviews/" + reviewId + "/decision",
                                        leadToken,
                                        fields("expectedVersion", 0, "decision", "APPROVE"));
                            });
            start.countDown();
            var edited = edit.get(15, TimeUnit.SECONDS);
            var decided = decision.get(15, TimeUnit.SECONDS);
            var stored = db.entity("task", enterprise, taskId);
            if (edited.status() == 200) {
                assertEquals(409, decided.status(), decided.body());
                assertEquals("Concurrent edit", stored.get("title"));
                assertEquals("PENDING", stored.get("review_status"));
                assertEquals(
                        "PENDING_APPROVAL",
                        db.entity("task_assignment", enterprise, assignment(taskId, employee))
                                .get("execution_status"));
            } else {
                assertEquals(409, edited.status(), edited.body());
                assertEquals(200, decided.status(), decided.body());
                assertEquals("Task", stored.get("title"));
                assertEquals("APPROVED", stored.get("review_status"));
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void bootstrapAuthenticationAndUnknownCredentialsAreClosed() throws Exception {
        assertEquals(
                "UNAUTHENTICATED",
                request(
                                "POST",
                                "/admin/enterprise-initializations",
                                null,
                                fields(
                                        "loginDomain",
                                        "new-" + UUID.randomUUID(),
                                        "name",
                                        "Another",
                                        "adminLoginName",
                                        "admin",
                                        "adminPassword",
                                        PASSWORD,
                                        "adminDisplayName",
                                        "Admin"),
                                401)
                        .get("code"));
        request("GET", "/me", null, null, 401);
        var bad =
                request(
                        "POST",
                        "/auth/login",
                        null,
                        fields(
                                "enterpriseDomain",
                                domain,
                                "loginName",
                                "unknown",
                                "password",
                                PASSWORD),
                        401);
        assertEquals("INVALID_CREDENTIALS", bad.get("code"));
        var profile = request("GET", "/me", login("employee"), null, 200);
        assertEquals(employee, profile.get("id"));
        assertFalse(json.writeValueAsString(profile).contains("password"));
        assertEquals("Asia/Shanghai", profile.get("businessTimezone"));
    }

    @Test
    void enterpriseInitializationIsIdempotentAndSecretFree() throws Exception {
        var body =
                fields(
                        "loginDomain",
                        "init-" + UUID.randomUUID(),
                        "name",
                        "New enterprise",
                        "businessTimezone",
                        "UTC",
                        "adminLoginName",
                        "first-admin",
                        "adminPassword",
                        PASSWORD,
                        "adminDisplayName",
                        "First administrator");
        var first =
                request(
                        "POST",
                        "/admin/enterprise-initializations",
                        null,
                        body,
                        201,
                        "Idempotency-Key",
                        "initialization-key", "X-Bootstrap-Token", "integration-tests-only-bootstrap");
        var retry =
                request(
                        "POST",
                        "/admin/enterprise-initializations",
                        null,
                        body,
                        201,
                        "Idempotency-Key",
                        "initialization-key", "X-Bootstrap-Token", "integration-tests-only-bootstrap");
        assertEquals(first, retry);
        assertFalse(json.writeValueAsString(first).contains(PASSWORD));
        body.put("name", "Different");
        request(
                "POST",
                "/admin/enterprise-initializations",
                adminToken,
                body,
                409,
                "Idempotency-Key",
                "initialization-key", "X-Bootstrap-Token", "integration-tests-only-bootstrap");
    }

    @Test
    void passwordChangeVerifiesOldSecretRevokesOnlyCurrentSessionAndPreservesData()
            throws Exception {
        String a = login("employee"), b = login("employee");
        var j = journal(a, today, 1);
        request(
                "POST",
                "/me/password",
                a,
                fields("currentPassword", "wrong", "newPassword", "new-integration-password"),
                403);
        request("GET", "/me", a, null, 200);
        request(
                "POST",
                "/me/password",
                a,
                fields("currentPassword", PASSWORD, "newPassword", "new-integration-password"),
                204);
        request("GET", "/me", a, null, 401);
        request("GET", "/work-logs/" + j.get("id"), b, null, 200);
        request(
                "POST",
                "/auth/login",
                null,
                fields("enterpriseDomain", domain, "loginName", "employee", "password", PASSWORD),
                401);
        request(
                "POST",
                "/auth/login",
                null,
                fields(
                        "enterpriseDomain",
                        domain,
                        "loginName",
                        "employee",
                        "password",
                        "new-integration-password"),
                200);
    }

    @Test
    void logoutAndExpiredSessionsCannotReadBusinessData() throws Exception {
        request("POST", "/auth/logout", employeeToken, null, 204);
        request("POST", "/auth/logout", employeeToken, null, 204);
        request("GET", "/me", employeeToken, null, 401);
        db.update(
                "UPDATE auth_session SET expires_at=? WHERE token_hash=?",
                OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(1),
                com.pandora6ix.backend.service.IdentityService.hash(peerToken));
        request("GET", "/me", peerToken, null, 401);
    }

    @Test
    void adminDoesNotBecomeABusinessManagerAndCannotForgeIdentity() throws Exception {
        var j = journal(employeeToken, today, 1);
        request("GET", "/work-logs/" + j.get("id"), adminToken, null, 403);
        request("GET", "/work-logs/" + UUID.randomUUID(), adminToken, null, 403);
        request(
                "POST",
                "/tasks",
                adminToken,
                taskBody("PERSONAL", List.of(admin), List.of(), null),
                403);
        var forged = taskBody("PERSONAL", List.of(employee), List.of(), null);
        forged.put("creatorId", founder);
        request("POST", "/tasks", employeeToken, forged, 400);
        request("GET", "/admin/users", employeeToken, null, 403);
    }

    @Test
    void nullJournalEntriesReturnFieldErrorsInsteadOfInternalErrors() throws Exception {
        var result =
                request(
                        "POST",
                        "/work-logs",
                        employeeToken,
                        fields(
                                "workDate",
                                today.toString(),
                                "entries",
                                Arrays.asList((Object) null)),
                        422);
        assertFalse(((List<?>) result.get("fieldErrors")).isEmpty());
    }

    @Test
    void journalEditWindowAndEntryDeletion() throws Exception {
        var j = journal(employeeToken, today, 2);
        String id = str(j, "id");
        var entries = (List<?>) j.get("entries");
        String first = str((Map<String, Object>) entries.get(0), "entryId");
        String second = str((Map<String, Object>) entries.get(1), "entryId");
        request("PUT", "/me/important-entries", employeeToken,
                fields("expectedVersion", 0, "entryIds", List.of(first, second)), 200);
        // 在原条目上删改：修改一条 + 删除一条，不追加新条目
        var patched =
                request(
                        "PATCH",
                        "/work-logs/" + id,
                        employeeToken,
                        fields(
                                "expectedVersion",
                                0,
                                "upsertEntries",
                                List.of(fields("entryId", second, "content", "Revised content")),
                                "deleteEntryIds",
                                List.of(first)),
                        200);
        var remain = (List<?>) patched.get("entries");
        assertEquals(1, remain.size());
        assertEquals("Revised content", str((Map<String, Object>) remain.get(0), "content"));
        var selection = request("GET", "/me/important-entries", employeeToken, null, 200);
        assertEquals(1, entries(selection).size());
        assertEquals(2L, ((Number) selection.get("version")).longValue());
        request("PUT", "/me/important-entries", employeeToken,
                fields("expectedVersion", 1, "entryIds", List.of(second)), 409);
        // 同一请求 upsert 与 delete 重叠
        request(
                "PATCH",
                "/work-logs/" + id,
                employeeToken,
                fields(
                        "expectedVersion",
                        1,
                        "upsertEntries",
                        List.of(fields("entryId", second, "content", "x")),
                        "deleteEntryIds",
                        List.of(second)),
                422);
        // 删除不属于该日志的条目
        request(
                "PATCH",
                "/work-logs/" + id,
                employeeToken,
                fields("expectedVersion", 1, "deleteEntryIds", List.of(UUID.randomUUID().toString())),
                422);
        // 非作者删除
        request("DELETE", "/work-logs/" + id, managerToken, null, 403);
        // 明确超过 24 小时，避免数据库微秒舍入影响实时边界；精确边界由 JournalEditWindowTests 验证
        db.update(
                "UPDATE work_log SET published_at=? WHERE id=?",
                java.time.OffsetDateTime.now().minusHours(25),
                id);
        request(
                "PATCH",
                "/work-logs/" + id,
                employeeToken,
                fields("expectedVersion", 1, "deleteEntryIds", List.of(second)),
                409);
        request("DELETE", "/work-logs/" + id, employeeToken, null, 409);
        // 恢复为窗口内：删除成功，删除后不可读且同日可重建
        db.update(
                "UPDATE work_log SET published_at=? WHERE id=?",
                java.time.OffsetDateTime.now(),
                id);
        request("DELETE", "/work-logs/" + id, employeeToken, null, 200);
        selection = request("GET", "/me/important-entries", employeeToken, null, 200);
        assertTrue(entries(selection).isEmpty());
        assertEquals(true, selection.get("hasManualSelection"));
        assertEquals(3L, ((Number) selection.get("version")).longValue());
        request("GET", "/work-logs/" + id, employeeToken, null, 404);
        var again = journal(employeeToken, today, 1);
        assertNotEquals(id, str(again, "id"));
    }

    @Test
    void disablingAccountsRevokesOldSessionsAndKeepsAuthorizedHistoricalReads() throws Exception {
        var journal = journal(employeeToken, today, 1);
        var command =
                fields(
                        "expectedVersion",
                        0,
                        "displayName",
                        "employee",
                        "orgUnitId",
                        team,
                        "supervisorUserId",
                        lead,
                        "status",
                        "DISABLED",
                        "roles",
                        List.of("EMPLOYEE"));
        request("PATCH", "/admin/users/" + employee, adminToken, command, 200);
        request("GET", "/me", employeeToken, null, 401);
        request("GET", "/work-logs/" + journal.get("id"), managerToken, null, 200);
        assertFalse(
                items(request("GET", "/tasks/recipient-candidates", managerToken, null, 200))
                        .stream()
                        .anyMatch(row -> employee.equals(row.get("id"))));
        request(
                "POST",
                "/tasks",
                managerToken,
                taskBody("DELEGATED", List.of(employee), List.of(), null),
                403);
        command.put("expectedVersion", 1);
        command.put("status", "ACTIVE");
        request("PATCH", "/admin/users/" + employee, adminToken, command, 200);
        request("GET", "/me", employeeToken, null, 401);
        request("GET", "/me", login("employee"), null, 200);
    }

    @Test
    void seekPaginationIncludesAllJournalCandidatesAndCompanyItems() throws Exception {
        journal(employeeToken, today, 3);
        journal(employeeToken, today.minusDays(1), 3);
        Set<Object> found = new HashSet<>();
        String cursor = null;
        do {
            var page =
                    request(
                            "GET",
                            "/me/important-entry-candidates?limit=2"
                                    + (cursor == null ? "" : "&cursor=" + cursor),
                            employeeToken,
                            null,
                            200);
            for (var row : items(page)) assertTrue(found.add(row.get("id")));
            cursor = (String) page.get("nextCursor");
        } while (cursor != null);
        assertEquals(6, found.size());
        var first = request("GET", "/work-logs?limit=1", employeeToken, null, 200);
        var second =
                request(
                        "GET",
                        "/work-logs?limit=1&cursor=" + first.get("nextCursor"),
                        employeeToken,
                        null,
                        200);
        assertNotEquals(items(first).getFirst().get("id"), items(second).getFirst().get("id"));
        assertNull(second.get("nextCursor"));
        for (int i = 0; i < 3; i++)
            request(
                    "POST",
                    "/company-important-items",
                    adminToken,
                    fields("title", "Item " + i, "content", "Content", "displayOrder", i),
                    201);
        var company = request("GET", "/company-important-items?limit=2", employeeToken, null, 200);
        var last =
                request(
                        "GET",
                        "/company-important-items?limit=2&cursor=" + company.get("nextCursor"),
                        employeeToken,
                        null,
                        200);
        assertEquals(1, items(last).size());
        assertNull(last.get("nextCursor"));
    }

    @Test
    void crossEnterpriseObjectsAndReferencesAreRejectedWithoutLeakage() throws Exception {
        var other =
                request(
                        "POST",
                        "/admin/enterprise-initializations",
                        adminToken,
                        fields(
                                "loginDomain",
                                "other-" + UUID.randomUUID(),
                                "name",
                                "Other",
                                "businessTimezone",
                                "UTC",
                                "adminLoginName",
                                "admin",
                                "adminPassword",
                                PASSWORD,
                                "adminDisplayName",
                                "Admin"),
                        201, "X-Bootstrap-Token", "integration-tests-only-bootstrap");
        var item =
                request(
                        "POST",
                        "/company-important-items",
                        adminToken,
                        fields(
                                "title",
                                "Private to enterprise",
                                "content",
                                "Content",
                                "displayOrder",
                                0),
                        201);
        String otherDomain = (String) other.get("loginDomain");
        String otherAdmin = (String) other.get("adminUserId");
        String otherToken =
                (String)
                        request(
                                        "POST",
                                        "/auth/login",
                                        null,
                                        fields(
                                                "enterpriseDomain",
                                                otherDomain,
                                                "loginName",
                                                "admin",
                                                "password",
                                                PASSWORD),
                                        200)
                                .get("accessToken");
        var identifierLogin=request("POST","/auth/login",null,fields("accountIdentifier","admin@"+otherDomain,"password",PASSWORD),200);
        assertEquals(otherAdmin,request("GET","/me",str(identifierLogin,"accessToken"),null,200).get("id"));
        var localIdentifierLogin=request("POST","/auth/login",null,fields("accountIdentifier","admin@"+domain,"password",PASSWORD),200);
        assertEquals(admin,request("GET","/me",str(localIdentifierLogin,"accessToken"),null,200).get("id"));
        request("POST","/auth/login",null,fields("accountIdentifier","admin@wrong-domain","password",PASSWORD),401);
        request("GET", "/company-important-items/" + item.get("id"), otherToken, null, 404);
        var task = createTask(employeeToken, "PERSONAL", List.of());
        request("GET", "/task-reviews/" + task.get("reviewId"), otherToken, null, 404);
        request(
                "POST",
                "/task-reviews/" + task.get("reviewId") + "/decision",
                otherToken,
                fields("expectedVersion", 0, "decision", "APPROVE"),
                404);
        request(
                "POST",
                "/admin/users",
                adminToken,
                fields(
                        "loginName",
                        "cross",
                        "password",
                        PASSWORD,
                        "displayName",
                        "Cross",
                        "orgUnitId",
                        other.get("rootOrgUnitId"),
                        "roles",
                        List.of("EMPLOYEE"), "gender", "MALE", "idNumber", "11010119900101001X", "phoneNumber", "13800000000"),
                404);
        assertTrue(
                db.rows(
                                "SELECT id FROM app_user WHERE enterprise_id=? AND"
                                        + " login_name='cross'",
                                enterprise)
                        .isEmpty());
    }

    @Test
    void hierarchyCyclesAndStaleVersionsAreAtomic() throws Exception {
        request(
                "PATCH",
                "/admin/org-units/" + department,
                adminToken,
                fields(
                        "expectedVersion",
                        0,
                        "name",
                        "Department",
                        "kind",
                        "DEPARTMENT",
                        "parentId",
                        team),
                422);
        request(
                "PATCH",
                "/admin/users/" + manager,
                adminToken,
                fields(
                        "expectedVersion",
                        0,
                        "displayName",
                        "Manager",
                        "orgUnitId",
                        department,
                        "supervisorUserId",
                        employee,
                        "status",
                        "ACTIVE",
                        "roles",
                        List.of("DEPARTMENT_MANAGER")),
                422);
        request(
                "PATCH",
                "/admin/users/" + employee,
                adminToken,
                fields(
                        "expectedVersion",
                        0,
                        "displayName",
                        "Changed",
                        "orgUnitId",
                        team,
                        "supervisorUserId",
                        lead,
                        "status",
                        "ACTIVE",
                        "roles",
                        List.of("EMPLOYEE")),
                200);
        request(
                "PATCH",
                "/admin/users/" + employee,
                adminToken,
                fields(
                        "expectedVersion",
                        0,
                        "displayName",
                        "Stale",
                        "orgUnitId",
                        team,
                        "supervisorUserId",
                        lead,
                        "status",
                        "ACTIVE",
                        "roles",
                        List.of("EMPLOYEE")),
                409);
        assertEquals("Changed", db.entity("app_user", enterprise, employee).get("display_name"));
    }

    @Test
    void organizationAndAccountPaginationRemainCompleteAndFilterBound() throws Exception {
        Set<Object> all = new HashSet<>();
        String cursor = null;
        do {
            var page =
                    request(
                            "GET",
                            "/admin/users?limit=2" + (cursor == null ? "" : "&cursor=" + cursor),
                            adminToken,
                            null,
                            200);
            for (var row : items(page)) assertTrue(all.add(row.get("id")));
            cursor = (String) page.get("nextCursor");
        } while (cursor != null);
        assertEquals(6, all.size());
        var page = request("GET", "/admin/users?limit=2", adminToken, null, 200);
        request(
                "GET",
                "/admin/users?q=employee&cursor=" + page.get("nextCursor"),
                adminToken,
                null,
                422);
        request("GET", "/admin/users?limit=101", adminToken, null, 422);
        assertEquals(3, items(request("GET", "/admin/org-units", adminToken, null, 200)).size());
    }

    @Test
    void tagsHonorRoleTenantPrimaryAndAndFiltering() throws Exception {
        var first =
                request(
                        "POST",
                        "/tags",
                        managerToken,
                        fields("name", "Shared", "colorHex", "#12abEF"),
                        201);
        var second =
                request(
                        "POST",
                        "/tags",
                        founderToken,
                        fields("name", "Shared", "colorHex", "#654321"),
                        201);
        request("POST", "/tags", employeeToken, fields("name", "No", "colorHex", "#123456"), 403);
        request(
                "PATCH",
                "/tags/" + first.get("id"),
                employeeToken,
                fields("expectedVersion", 0, "name", "No"),
                403);
        request(
                "PATCH",
                "/tags/" + first.get("id"),
                founderToken,
                fields("expectedVersion", 0, "colorHex", "#111111"),
                200);
        request(
                "POST",
                "/tasks",
                employeeToken,
                taskBody("PERSONAL", List.of(employee), List.of((String) first.get("id")), null),
                422);
        var a =
                request(
                        "POST",
                        "/tasks",
                        employeeToken,
                        taskBody(
                                "PERSONAL",
                                List.of(employee),
                                List.of((String) first.get("id"), (String) second.get("id")),
                                (String) second.get("id")),
                        201);
        approved((String) a.get("id"));
        var b =
                request(
                        "POST",
                        "/tasks",
                        employeeToken,
                        taskBody(
                                "PERSONAL",
                                List.of(employee),
                                List.of((String) first.get("id")),
                                (String) first.get("id")),
                        201);
        approved((String) b.get("id"));
        var page =
                request(
                        "GET",
                        "/tasks?tagIds=" + first.get("id") + "," + second.get("id"),
                        employeeToken,
                        null,
                        200);
        assertEquals(1, items(page).size());
        assertEquals("#654321", items(page).getFirst().get("displayColor"));
    }

    @Test
    void recipientsIncludeAllActiveBusinessMembersAcrossDepartments() throws Exception {
        String other = createOrg("Other", "DEPARTMENT", root),
                otherTeam = createOrg("Other team", "TEAM", other);
        String outside = createUser("outside", otherTeam, null, List.of("EMPLOYEE"));
        var candidates =
                items(request("GET", "/tasks/recipient-candidates?scope=enterprise", managerToken, null, 200));
        var ids = candidates.stream().map(r -> r.get("id")).toList();
        assertTrue(ids.containsAll(List.of(lead, employee, peer, outside, founder)));
        assertFalse(ids.contains(manager));
        // 任何业务用户都可访问候选列表；纯 ADMIN 之外不区分职级
        request("GET", "/tasks/recipient-candidates?scope=enterprise", employeeToken, null, 200);
        request("GET", "/tasks/recipient-candidates", employeeToken, null, 403);
        var contacts = items(request("GET", "/tasks/recipient-candidates", managerToken, null, 200))
                .stream().map(r -> r.get("id")).toList();
        assertTrue(contacts.contains(employee));
        assertFalse(contacts.contains(outside));
        var task =
                request(
                        "POST",
                        "/tasks",
                        managerToken,
                        taskBody("DELEGATED", List.of(employee, outside), List.of(), null),
                        201);
        approved((String) task.get("id"));
    }

    @Test
    void tasksArePendingAndUnapprovedAssignmentsCannotExecute() throws Exception {
        var task = createTask(managerToken, "DELEGATED", List.of(employee, peer));
        assertEquals("PENDING", task.get("reviewStatus"));
        String id = (String) task.get("id");
        assertTrue(items(request("GET", "/tasks", employeeToken, null, 200)).isEmpty());
        request("GET", "/tasks/" + id, employeeToken, null, 404);
        request(
                "POST",
                "/task-assignments/" + assignment(id, employee) + "/progress-records",
                employeeToken,
                fields("expectedVersion", 0, "progressPercent", 100),
                409);
        assertTrue(items(request("GET", "/task-reviews", managerToken, null, 200)).isEmpty());
        request("GET", "/inbox", employeeToken, null, 404);
        var founderTask = request(
                "POST",
                "/tasks",
                founderToken,
                taskBody("PERSONAL", List.of(founder), List.of(), null),
                201);
        assertEquals("APPROVED", founderTask.get("reviewStatus"));
        request(
                "POST",
                "/tasks",
                employeeToken,
                taskBody("PERSONAL", List.of(peer), List.of(), null),
                422);
    }

    @Test
    void pendingEditRefreshesSnapshotAndApprovedEditSubmitsProposal() throws Exception {
        var task = createTask(employeeToken, "PERSONAL", List.of(employee));
        String id = (String) task.get("id");
        var patch =
                fields(
                        "expectedVersion",
                        0,
                        "title",
                        "Changed",
                        "description",
                        "New",
                        "priorityLevel",
                        4,
                        "timeKind",
                        "ALL_DAY",
                        "startDate",
                        today.toString(),
                        "endDate",
                        today.toString(),
                        "tagIds",
                        List.of());
        request("PATCH", "/tasks/" + id, employeeToken, patch, 200);
        var reviews =
                db.rows(
                        "SELECT * FROM task_review WHERE enterprise_id=? AND task_id=? ORDER BY"
                                + " attempt_no",
                        enterprise,
                        id);
        assertEquals(2, reviews.size());
        assertEquals(0, number(reviews.getFirst(), "task_version"));
        assertEquals(1, number(reviews.getLast(), "task_version"));
        assertTrue(str(reviews.getLast(), "submitted_snapshot").contains("Changed"));
        request("PATCH", "/tasks/" + id, employeeToken, patch, 409);
        approved(id);
        patch.put("expectedVersion", 1);
        var proposal=request("PATCH", "/tasks/" + id, employeeToken, patch, 200);
        assertNotNull(proposal.get("pendingEditReviewId"));
        assertEquals("APPROVED",proposal.get("reviewStatus"));
    }

    @Test
    void pendingEditsRecheckCurrentRecipientsAndSupervisor() throws Exception {
        var delegated = createTask(managerToken, "DELEGATED", List.of(employee));
        String task = (String) delegated.get("id");
        var patch =
                fields(
                        "expectedVersion",
                        0,
                        "title",
                        "Edited",
                        "priorityLevel",
                        3,
                        "timeKind",
                        "ALL_DAY",
                        "startDate",
                        today.toString(),
                        "endDate",
                        today.toString(),
                        "tagIds",
                        List.of());
        db.update(
                "UPDATE app_user SET status='DISABLED' WHERE enterprise_id=? AND id=?",
                enterprise,
                employee);
        request("PATCH", "/tasks/" + task, managerToken, patch, 403);
        assertEquals(0, number(db.entity("task", enterprise, task), "version"));
        var personal = createTask(leadToken, "PERSONAL", List.of(lead));
        String personalId = (String) personal.get("id");
        db.update(
                "UPDATE app_user SET supervisor_user_id=? WHERE enterprise_id=? AND id=?",
                founder,
                enterprise,
                lead);
        request("PATCH", "/tasks/" + personalId, leadToken, patch, 200);
        var snapshots =
                db.rows(
                        "SELECT * FROM task_review WHERE enterprise_id=? AND task_id=? ORDER BY"
                                + " attempt_no",
                        enterprise,
                        personalId);
        assertEquals(manager, snapshots.getFirst().get("reviewer_user_id"));
        assertEquals(founder, snapshots.getLast().get("reviewer_user_id"));
    }

    @Test
    void timedTasksMayCrossDaysWhileIncreasingEndpointsAreRequired() throws Exception {
        var body = taskBody("PERSONAL", List.of(employee), List.of(), null);
        body.put("timeKind", "TIMED");
        body.put("startTime", "09:15:00");
        body.put("endTime", "10:30");
        request("POST", "/tasks", employeeToken, body, 422);
        body.put("startTime", "09:15");
        request("POST", "/tasks", employeeToken, body, 201);
        // 跨天 TIMED 允许：22:30 → 次日 02:15，结束时刻可以早于开始时刻
        body.put("startTime", "22:30");
        body.put("endTime", "02:15");
        body.put("endDate", today.plusDays(1).toString());
        request("POST", "/tasks", employeeToken, body, 201);
        // 同日必须正时长：同刻或不递增按 422 拒绝
        body.put("startTime", "09:15");
        body.put("endTime", "09:15");
        body.put("endDate", today.toString());
        request("POST", "/tasks", employeeToken, body, 422);
        body.put("endTime", "08:00");
        request("POST", "/tasks", employeeToken, body, 422);
    }

    @Test
    void reviewDetailExposesRequestorAndRecipientNames() throws Exception {
        var created = createTask(employeeToken, "PERSONAL", List.of(employee));
        String task = (String) created.get("id");
        var pending = items(request("GET", "/task-reviews?scope=pending", leadToken, null, 200));
        var row = pending.stream().filter(r -> task.equals(str(r, "taskId"))).findFirst().orElseThrow();
        var detail = request("GET", "/task-reviews/" + row.get("id"), leadToken, null, 200);
        // 请求人 / 审批人展示名：displayName 与登录名同名（createUser 用 login 作 displayName）
        assertEquals("employee", str(detail, "submittedByName"));
        assertEquals("lead", str(detail, "reviewerName"));
        var recipients = (List<Map<String, Object>>) detail.get("recipients");
        assertEquals(1, recipients.size());
        assertEquals(employee, str(recipients.getFirst(), "id"));
        assertEquals("employee", str(recipients.getFirst(), "displayName"));
    }

    @Test
    void reviewDetailExecutorsCarryNamesAndFollowSubmittedSnapshot() throws Exception {
        // 派发给两人的申请：执行人逐个返回，且带真实姓名与职位
        var delegated = createTask(leadToken, "DELEGATED", List.of(employee, peer));
        var detail = request("GET", "/task-reviews/" + delegated.get("reviewId"), managerToken, null, 200);
        assertEquals(2, ((List<?>) detail.get("recipients")).size());
        assertEquals(Set.of("employee", "peer"), recipientNames(detail));
        assertTrue(((List<Map<String, Object>>) detail.get("recipients")).stream()
                .allMatch(r -> str(r, "jobTitle") != null));
        // 快照不可变：任务当前执行关系变化后，旧审批仍显示提交当时申请的执行人
        db.update("DELETE FROM task_assignment WHERE enterprise_id=? AND task_id=?", enterprise, str(delegated, "id"));
        assertEquals(
                Set.of("employee", "peer"),
                recipientNames(request("GET", "/task-reviews/" + delegated.get("reviewId"), managerToken, null, 200)));
    }

    @SuppressWarnings("unchecked")
    private static Set<String> recipientNames(Map<String, Object> detail) {
        return ((List<Map<String, Object>>) detail.get("recipients"))
                .stream().map(r -> str(r, "displayName")).collect(java.util.stream.Collectors.toSet());
    }

    @Test
    void avatarUploadsAndServesRealImageBytes() throws Exception {
        String payload = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aHZkAAAAASUVORK5CYII=";
        String dataUrl = "data:image/png;base64," + payload;
        request("PUT", "/users/" + employee + "/avatar", employeeToken, fields("dataUrl", dataUrl), 204);
        var stored = rawBytes("GET", "/users/" + employee + "/avatar", employeeToken);
        assertEquals(200, stored.status());
        assertArrayEquals(Base64.getDecoder().decode(payload), Base64.getDecoder().decode(stored.body()));
        assertEquals(dataUrl,db.entity("app_user",enterprise,employee).get("avatar_image"));
        var managerRead=rawBytes("GET","/users/"+employee+"/avatar",managerToken);
        assertEquals(200,managerRead.status());
        assertArrayEquals(Base64.getDecoder().decode(payload),Base64.getDecoder().decode(managerRead.body()));
        var freshSession=rawBytes("GET","/users/"+employee+"/avatar",session(employee));
        assertArrayEquals(Base64.getDecoder().decode(payload),Base64.getDecoder().decode(freshSession.body()));
        // 未设置头像返回 404，客户端回退到姓名首字而不是占位假图
        assertEquals(404, rawBytes("GET", "/users/" + manager + "/avatar", employeeToken).status());
        // 他人头像可读取（审批详情要显示请求人/执行人真实头像），但不能代改
        request("PUT", "/users/" + manager + "/avatar", employeeToken, fields("dataUrl", dataUrl), 403);
        request("PUT", "/users/" + employee + "/avatar", employeeToken, fields("dataUrl", "https://x/a.png"), 422);
    }

    @Test
    void allDayTaskMaySpanMultipleDays() throws Exception {
        var body = taskBody("PERSONAL", List.of(employee), List.of(), null);
        body.put("endDate", today.plusDays(3).toString());
        var created = request("POST", "/tasks", employeeToken, body, 201);
        var stored =
                db.one(
                        "SELECT * FROM task WHERE enterprise_id=? AND id=?",
                        enterprise,
                        created.get("id"));
        assertEquals(today.plusDays(3).toString(), str(stored, "end_date"));
        assertNull(stored.get("start_minute"));
        assertNull(stored.get("end_minute"));
    }

    @Test
    void progressIsAppendOnlyAndOneHundredDoesNotComplete() throws Exception {
        var task = createTask(employeeToken, "PERSONAL", List.of(employee));
        String id = (String) task.get("id");
        approved(id);
        String assignment = assignment(id, employee);
        request(
                "POST",
                "/task-assignments/" + assignment + "/progress-records",
                peerToken,
                fields("expectedVersion", 0, "progressPercent", 20),
                404);
        var result =
                request(
                        "POST",
                        "/task-assignments/" + assignment + "/progress-records",
                        employeeToken,
                        fields("expectedVersion", 0, "progressPercent", 100),
                        201);
        assertEquals("ACTIVE", ((Map<?, ?>) result.get("assignment")).get("executionStatus"));
        request(
                "POST",
                "/task-assignments/" + assignment + "/progress-records",
                employeeToken,
                fields("expectedVersion", 0, "progressPercent", 50),
                409);
        assertEquals(
                1,
                db.rows("SELECT id FROM task_progress_record WHERE enterprise_id=?", enterprise)
                        .size());
        request(
                "POST",
                "/tasks/" + id + "/complete",
                employeeToken,
                fields("expectedAssignmentVersion", 1),
                200);
        acceptCompletion(id, leadToken);
        var row = db.entity("task_assignment", enterprise, assignment);
        assertEquals("CREATOR_ACCEPTANCE", row.get("completion_source"));
        assertEquals(lead, row.get("completed_by_user_id"));
        assertNotNull(row.get("completed_at"));
        request(
                "POST",
                "/tasks/" + id + "/complete",
                employeeToken,
                fields("expectedAssignmentVersion", 2),
                409);
    }

    @Test
    void delegatedCompletionRequiresCreatorAcceptanceForWholeTask() throws Exception {
        var task = createTask(managerToken, "DELEGATED", List.of(employee, peer));
        String id = (String) task.get("id");
        approved(id);
        request(
                "POST",
                "/tasks/" + id + "/complete",
                managerToken,
                fields("expectedAssignmentVersion", 0),
                409);
        var submit =
                request(
                        "POST",
                        "/task-assignments/" + assignment(id, employee) + "/completion-requests",
                        employeeToken,
                        fields("expectedVersion", 0, "note", "Done"),
                        201);
        String requestId = (String) ((Map<?, ?>) submit.get("request")).get("id");
        request(
                "POST",
                "/task-completion-requests/" + requestId + "/decision",
                leadToken,
                fields("expectedVersion", 0, "decision", "ACCEPT"),
                404);
        request(
                "POST",
                "/task-completion-requests/" + requestId + "/decision",
                managerToken,
                fields("expectedVersion", 0, "decision", "ACCEPT"),
                200);
        assertEquals(
                "CREATOR_ACCEPTANCE",
                db.entity("task_assignment", enterprise, assignment(id, employee))
                        .get("completion_source"));
        assertEquals(
                "COMPLETED",
                db.entity("task_assignment", enterprise, assignment(id, peer))
                        .get("execution_status"));
        request(
                "POST",
                "/task-completion-requests/" + requestId + "/decision",
                managerToken,
                fields("expectedVersion", 1, "decision", "ACCEPT"),
                409);
    }

    @Test
    void rejectedAcceptanceReactivatesAssignmentWithoutRewritingHistory() throws Exception {
        var task = createTask(managerToken, "DELEGATED", List.of(employee));
        String id = (String) task.get("id");
        approved(id);
        String assignment = assignment(id, employee);
        var first =
                request(
                        "POST",
                        "/task-assignments/" + assignment + "/completion-requests",
                        employeeToken,
                        fields("expectedVersion", 0),
                        201);
        String requestId = (String) ((Map<?, ?>) first.get("request")).get("id");
        request(
                "POST",
                "/task-completion-requests/" + requestId + "/decision",
                managerToken,
                fields("expectedVersion", 0, "decision", "REJECT", "comment", "Needs work"),
                200);
        assertEquals(
                "ACTIVE",
                db.entity("task_assignment", enterprise, assignment).get("execution_status"));
        assertNull(db.entity("task_assignment", enterprise, assignment).get("completed_at"));
        request(
                "POST",
                "/task-assignments/" + assignment + "/completion-requests",
                employeeToken,
                fields("expectedVersion", 2),
                201);
        assertEquals(
                2,
                db.rows("SELECT id FROM task_completion_request WHERE enterprise_id=?", enterprise)
                        .size());
    }

    @Test
    void idempotencyReplaysWithoutDuplicatingHistoryAndRejectsDifferentBodies() throws Exception {
        var body = taskBody("PERSONAL", List.of(employee), List.of(), null);
        var first =
                request("POST", "/tasks", employeeToken, body, 201, "Idempotency-Key", "task-key");
        var replay =
                request("POST", "/tasks", employeeToken, body, 201, "Idempotency-Key", "task-key");
        assertEquals(first.get("id"), replay.get("id"));
        body.put("title", "Different");
        assertEquals(
                "IDEMPOTENCY_CONFLICT",
                request("POST", "/tasks", employeeToken, body, 409, "Idempotency-Key", "task-key")
                        .get("code"));
        String id = (String) first.get("id");
        approved(id);
        String assignment = assignment(id, employee);
        var progress = fields("expectedVersion", 0, "progressPercent", 100);
        request(
                "POST",
                "/task-assignments/" + assignment + "/progress-records",
                employeeToken,
                progress,
                201,
                "Idempotency-Key",
                "progress-key");
        request(
                "POST",
                "/task-assignments/" + assignment + "/progress-records",
                employeeToken,
                progress,
                201,
                "Idempotency-Key",
                "progress-key");
        assertEquals(
                1,
                db.rows("SELECT id FROM task_progress_record WHERE enterprise_id=?", enterprise)
                        .size());
        var complete = fields("expectedAssignmentVersion", 1);
        var completed =
                request(
                        "POST",
                        "/tasks/" + id + "/complete",
                        employeeToken,
                        complete,
                        200,
                        "Idempotency-Key",
                        "complete-key");
        assertEquals(
                completed.get("completedAt"),
                request(
                                "POST",
                                "/tasks/" + id + "/complete",
                                employeeToken,
                                complete,
                                200,
                                "Idempotency-Key",
                                "complete-key")
                        .get("completedAt"));
    }

    @Test
    void concurrentIdempotentCreationAndJournalPublicationAreAtomic() throws Exception {
        var body =
                fields(
                        "workDate",
                        today.toString(),
                        "entries",
                        List.of(fields("clientEntryKey", "one", "content", "Concurrent")));
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a =
                    executor.submit(
                            () ->
                                    raw(
                                            "POST",
                                            "/work-logs",
                                            employeeToken,
                                            body,
                                            "Idempotency-Key",
                                            "same"));
            var b =
                    executor.submit(
                            () ->
                                    raw(
                                            "POST",
                                            "/work-logs",
                                            employeeToken,
                                            body,
                                            "Idempotency-Key",
                                            "same"));
            assertEquals(201, a.get(30, TimeUnit.SECONDS).status());
            assertEquals(201, b.get(30, TimeUnit.SECONDS).status());
            assertEquals(
                    1,
                    db.rows(
                                    "SELECT id FROM work_log WHERE enterprise_id=? AND"
                                            + " author_user_id=?",
                                    enterprise,
                                    employee)
                            .size());
            var c = executor.submit(() -> raw("POST", "/work-logs", peerToken, body));
            var d = executor.submit(() -> raw("POST", "/work-logs", peerToken, body));
            assertEquals(
                    Set.of(201, 409),
                    Set.of(
                            c.get(30, TimeUnit.SECONDS).status(),
                            d.get(30, TimeUnit.SECONDS).status()));
        }
    }

    @Test
    void calendarUsesCompleteMonthRangeHasNoLogsAndCanPageHistoricalTasks() throws Exception {
        var body = taskBody("PERSONAL", List.of(employee), List.of(), null);
        body.put("startDate", "2020-08-01");
        body.put("endDate", "2020-08-02");
        var first = request("POST", "/tasks", employeeToken, body, 201);
        approved((String) first.get("id"));
        var second = request("POST", "/tasks", employeeToken, body, 201);
        approved((String) second.get("id"));
        var page =
                request(
                        "GET",
                        "/calendar?mode=month&anchorDate=2020-08-15&limit=1",
                        employeeToken,
                        null,
                        200);
        assertEquals("2020-07-27", page.get("rangeStart"));
        assertEquals("2020-09-06", page.get("rangeEnd"));
        assertEquals(2, page.get("totalCount"));
        assertFalse(page.containsKey("logs"));
        var next =
                request(
                        "GET",
                        "/calendar?mode=month&anchorDate=2020-08-15&limit=1&cursor="
                                + page.get("nextCursor"),
                        employeeToken,
                        null,
                        200);
        assertNull(next.get("nextCursor"));
        assertNotEquals(
                ((List<?>) page.get("tasks")).getFirst(), ((List<?>) next.get("tasks")).getFirst());
        request("GET", "/calendar?mode=year&anchorDate=2020-08-15", employeeToken, null, 422);
    }

    @Test
    void journalsAreDailyUniqueStableAndOnlyAuthorEditable() throws Exception {
        var journal = journal(employeeToken, today, 2);
        String id = (String) journal.get("id"),
                entry = (String) entries(journal).getFirst().get("id");
        var duplicate =
                request(
                        "POST",
                        "/work-logs",
                        employeeToken,
                        fields(
                                "workDate",
                                today.toString(),
                                "entries",
                                List.of(
                                        fields(
                                                "clientEntryKey",
                                                "new",
                                                "content",
                                                "Do not merge"))),
                        409);
        assertEquals(id, duplicate.get("existingJournalId"));
        var edited =
                request(
                        "PATCH",
                        "/work-logs/" + id,
                        employeeToken,
                        fields(
                                "expectedVersion",
                                0,
                                "upsertEntries",
                                List.of(
                                        fields("entryId", entry, "content", "Corrected"),
                                        fields("clientEntryKey", "new", "content", "Added"))),
                        200);
        assertEquals(3, entries(edited).size());
        assertEquals(entry, entries(edited).getFirst().get("id"));
        assertEquals(
                "Corrected",
                request("GET", "/work-log-entries/" + entry, employeeToken, null, 200)
                        .get("content"));
        assertFalse(
                request("GET", "/work-log-entries/" + entry, employeeToken, null, 200)
                        .containsKey("entries"));
        request("GET", "/work-logs/" + id, peerToken, null, 404);
        request("GET", "/work-logs/" + id, managerToken, null, 200);
        request(
                "PATCH",
                "/work-logs/" + id,
                managerToken,
                fields("expectedVersion", 1, "upsertEntries", List.of()),
                403);
        request(
                "PATCH",
                "/work-logs/" + id,
                employeeToken,
                fields(
                        "expectedVersion",
                        0,
                        "upsertEntries",
                        List.of(fields("entryId", entry, "content", "Stale"))),
                409);
        assertEquals(
                "Corrected",
                request("GET", "/work-log-entries/" + entry, employeeToken, null, 200)
                        .get("content"));
    }

    @Test
    void invalidJournalPatchRollsBackAllEntriesAndVersion() throws Exception {
        var journal = journal(employeeToken, today, 2);
        String id = (String) journal.get("id"),
                entry = (String) entries(journal).getFirst().get("id");
        request(
                "PATCH",
                "/work-logs/" + id,
                employeeToken,
                fields(
                        "expectedVersion",
                        0,
                        "upsertEntries",
                        List.of(
                                fields("entryId", entry, "content", "Should roll back"),
                                fields(
                                        "entryId",
                                        UUID.randomUUID().toString(),
                                        "content",
                                        "Invalid"))),
                404);
        var latest = request("GET", "/work-logs/" + id, employeeToken, null, 200);
        assertEquals(0, latest.get("version"));
        assertEquals("Work content 0", entries(latest).getFirst().get("content"));
    }

    @Test
    void tenDayCandidatesDefaultSelectionAndManualEmptyArePreserved() throws Exception {
        journal(employeeToken, today.minusDays(10), 1);
        journal(employeeToken, today.minusDays(9), 2);
        journal(employeeToken, today, 2);
        assertEquals(
                4,
                items(request("GET", "/me/important-entry-candidates", employeeToken, null, 200))
                        .size());
        var defaults = request("GET", "/me/important-entries", employeeToken, null, 200);
        assertEquals(4, entries(defaults).size());
        assertEquals(false, defaults.get("hasManualSelection"));
        var empty =
                request(
                        "PUT",
                        "/me/important-entries",
                        employeeToken,
                        fields("expectedVersion", 0, "entryIds", List.of()),
                        200);
        assertTrue(entries(empty).isEmpty());
        assertEquals(true, empty.get("hasManualSelection"));
        assertTrue(
                entries(request("GET", "/me/important-entries", employeeToken, null, 200))
                        .isEmpty());
        request(
                "PUT",
                "/me/important-entries",
                employeeToken,
                fields("expectedVersion", 0, "entryIds", List.of()),
                409);
    }

    @Test
    void moreThanTenCandidatesNeedManualSelectionAndInvalidSaveIsAtomic() throws Exception {
        var published = journal(employeeToken, today, 11);
        var selection = request("GET", "/me/important-entries", employeeToken, null, 200);
        assertEquals(true, selection.get("requiresSelection"));
        assertTrue(entries(selection).isEmpty());
        List<Object> ids = entries(published).stream().map(r -> r.get("id")).toList();
        request(
                "PUT",
                "/me/important-entries",
                employeeToken,
                fields("expectedVersion", 0, "entryIds", ids),
                422);
        request(
                "PUT",
                "/me/important-entries",
                employeeToken,
                fields("expectedVersion", 0, "entryIds", ids.subList(0, 10)),
                200);
        var peerJournal = journal(peerToken, today, 1);
        request(
                "PUT",
                "/me/important-entries",
                employeeToken,
                fields(
                        "expectedVersion",
                        1,
                        "entryIds",
                        List.of(entries(peerJournal).getFirst().get("id"))),
                422);
        assertEquals(
                10,
                entries(request("GET", "/me/important-entries", employeeToken, null, 200)).size());
    }

    @Test
    void expiredExistingSelectionsSurviveButNewExpiredCandidatesAreRejected() throws Exception {
        var journal = journal(employeeToken, today, 2);
        String id = (String) journal.get("id"),
                selected = (String) entries(journal).getFirst().get("id"),
                other = (String) entries(journal).getLast().get("id");
        request(
                "PUT",
                "/me/important-entries",
                employeeToken,
                fields("expectedVersion", 0, "entryIds", List.of(selected)),
                200);
        db.update(
                "UPDATE work_log SET work_date=? WHERE enterprise_id=? AND id=?",
                today.minusDays(10),
                enterprise,
                id);
        var set = request("GET", "/me/important-entries", employeeToken, null, 200);
        assertEquals(1, entries(set).size());
        assertEquals(false, entries(set).getFirst().get("eligible"));
        request(
                "PUT",
                "/me/important-entries",
                employeeToken,
                fields("expectedVersion", 1, "entryIds", List.of(selected)),
                200);
        request(
                "PUT",
                "/me/important-entries",
                employeeToken,
                fields("expectedVersion", 2, "entryIds", List.of(selected, other)),
                422);
    }

    @Test
    void missingTimezoneAndInvalidTimezoneNeverUseClientDefaults() throws Exception {
        request(
                "PATCH",
                "/admin/enterprise",
                adminToken,
                fields("expectedVersion", 0, "businessTimezone", "Wrong/Timezone"),
                422);
        db.update("UPDATE enterprise SET business_timezone=NULL WHERE id=?", enterprise);
        assertEquals(
                "BUSINESS_TIMEZONE_NOT_CONFIGURED",
                request("GET", "/dashboard", employeeToken, null, 409).get("code"));
        request(
                "PATCH",
                "/admin/enterprise",
                adminToken,
                fields("expectedVersion", 0, "businessTimezone", "UTC"),
                200);
        assertEquals(
                "UTC", request("GET", "/me", employeeToken, null, 200).get("businessTimezone"));
    }

    @Test
    void companyItemsDashboardAndStatisticsUseAuthorizedSourceFacts() throws Exception {
        var item =
                request(
                        "POST",
                        "/company-important-items",
                        adminToken,
                        fields(
                                "title",
                                "Company title",
                                "content",
                                "Full content",
                                "displayOrder",
                                0),
                        201);
        String id = (String) item.get("id");
        request(
                "POST",
                "/company-important-items",
                employeeToken,
                fields("title", "No", "content", "No", "displayOrder", 0),
                403);
        request(
                "POST",
                "/company-important-items",
                managerToken,
                fields("title", "Restricted", "content", "Pending scope", "displayOrder", 0),
                409);
        request(
                "PATCH",
                "/company-important-items/" + id,
                founderToken,
                fields(
                        "expectedVersion",
                        0,
                        "title",
                        "Changed",
                        "content",
                        "Full changed content",
                        "displayOrder",
                        1),
                200);
        request(
                "PATCH",
                "/company-important-items/" + id,
                founderToken,
                fields(
                        "expectedVersion",
                        0,
                        "title",
                        "Stale",
                        "content",
                        "Stale",
                        "displayOrder",
                        1),
                409);
        var task = createTask(employeeToken, "PERSONAL", List.of(employee));
        approved((String) task.get("id"));
        request(
                "POST",
                "/tasks/" + task.get("id") + "/complete",
                employeeToken,
                fields("expectedAssignmentVersion", 0),
                200);
        acceptCompletion((String) task.get("id"), leadToken);
        createTask(employeeToken, "PERSONAL", List.of(employee));
        var stats = request("GET", "/statistics", employeeToken, null, 200);
        assertEquals(1, stats.get("total"));
        assertEquals(1, stats.get("completed"));
        assertEquals(0, stats.get("uncompleted"));
        journal(employeeToken, today, 2);
        var dashboard = request("GET", "/dashboard", employeeToken, null, 200);
        assertTrue(
                dashboard
                        .keySet()
                        .containsAll(
                                List.of(
                                        "companyImportantItems",
                                        "companyTasks",
                                        "personalImportantEntries",
                                        "workEntries",
                                        "statistics")));
        assertEquals(2, items((Map<String, Object>) dashboard.get("workEntries")).size());
        assertEquals(
                "Full changed content",
                request("GET", "/company-important-items/" + id, employeeToken, null, 200)
                        .get("content"));
    }

    private Map<String, Object> personnelCommand(String name) {
        return fields("loginName", name, "password", PASSWORD, "displayName", name,
                "orgUnitId", team, "supervisorUserId", lead, "jobTitle", "Developer",
                "roles", List.of("EMPLOYEE"), "gender", "FEMALE",
                "idNumber", "11010119900101001X", "phoneNumber", "+86 (010) 1234-5678");
    }

    private Map<String, Object> personnelPatch(String id, long version, List<String> roles) {
        var row = db.entity("app_user", enterprise, id);
        return fields("expectedVersion", version, "displayName", row.get("display_name"),
                "orgUnitId", row.get("org_unit_id"), "supervisorUserId", row.get("supervisor_user_id"),
                "jobTitle", row.get("job_title"), "status", row.get("status"), "roles", roles);
    }

    @Test
    void ordinaryPersonnelRequireTeamsAndLegacyAssignmentsCanBeCorrected() throws Exception {
        var create = personnelCommand("department-employee");
        for (String org : new String[]{null, root, department}) {
            create.put("orgUnitId", org);
            assertEquals("PERSONNEL_ORGANIZATION_MISMATCH", request("POST", "/admin/users", adminToken, create, 422).get("code"));
        }
        create.put("orgUnitId", team);
        var created = request("POST", "/admin/users", adminToken, create, 201);
        String id = str(created, "id");
        var move = personnelPatch(id, 0, List.of("EMPLOYEE"));
        move.put("orgUnitId", department);
        assertEquals("PERSONNEL_ORGANIZATION_MISMATCH", request("PATCH", "/admin/users/" + id, adminToken, move, 422).get("code"));
        assertEquals("PERSONNEL_ORGANIZATION_MISMATCH", request("POST", "/admin/users/" + id + "/job-change", adminToken,
                fields("expectedVersion", 0, "orgUnitId", department, "roles", List.of("EMPLOYEE")), 422).get("code"));
        db.update("UPDATE app_user SET org_unit_id=? WHERE enterprise_id=? AND id=?", department, enterprise, id);
        var legacy = personnelPatch(id, 0, List.of("EMPLOYEE"));
        legacy.put("displayName", "Legacy staff member");
        request("PATCH", "/admin/users/" + id, adminToken, legacy, 200);
        request("POST", "/admin/users/" + id + "/departure", adminToken,
                fields("expectedVersion", 1, "departureDate", today.toString()), 200);
        request("POST", "/admin/users/" + id + "/departure-reversal", adminToken, fields("expectedVersion", 2), 422);
        var restored = request("POST", "/admin/users/" + id + "/departure-reversal", adminToken,
                fields("expectedVersion", 2, "orgUnitId", team), 200);
        assertEquals(team, restored.get("orgUnitId"));
        assertEquals(lead, restored.get("supervisorUserId"));
    }

    @Test
    void leadershipSlotsAreScopedAndConcurrentClaimsHaveOneWinner() throws Exception {
        var secondFounder = personnelCommand("second-founder");
        secondFounder.putAll(fields("roles", List.of("FOUNDER"), "orgUnitId", root, "supervisorUserId", null));
        assertEquals("LEADERSHIP_ROLE_TAKEN", request("POST", "/admin/users", adminToken, secondFounder, 409).get("code"));
        var secondManager = personnelCommand("second-manager");
        secondManager.putAll(fields("roles", List.of("DEPARTMENT_MANAGER"), "orgUnitId", department, "supervisorUserId", founder));
        assertEquals("LEADERSHIP_ROLE_TAKEN", request("POST", "/admin/users", adminToken, secondManager, 409).get("code"));
        String vacantTeam = createOrg("Vacant Team", "TEAM", department);
        var first = personnelPatch(employee, 0, List.of("TEAM_LEAD"));
        var second = personnelPatch(peer, 0, List.of("TEAM_LEAD"));
        first.putAll(fields("orgUnitId", vacantTeam, "supervisorUserId", manager));
        second.putAll(fields("orgUnitId", vacantTeam, "supervisorUserId", manager));
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> { start.await(); return raw("PATCH", "/admin/users/" + employee, adminToken, first); });
            var b = executor.submit(() -> { start.await(); return raw("PATCH", "/admin/users/" + peer, adminToken, second); });
            start.countDown();
            var results = List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
            assertEquals(List.of(200, 409), results.stream().map(Result::status).sorted().toList());
            assertTrue(results.stream().anyMatch(result -> result.status() == 409 && result.body().contains("LEADERSHIP_ROLE_TAKEN")));
        }
        assertTrue(((List<?>) user(lead).get("roles")).contains("TEAM_LEAD"));
    }

    @Test
    void reversingDepartureRestoresEmploymentAndKeepsPriorAccountAvailability() throws Exception {
        request("POST", "/admin/users/" + employee + "/departure", adminToken,
                fields("expectedVersion", 0, "departureDate", today.toString()), 200);
        request("POST", "/admin/users/" + employee + "/departure-reversal", adminToken, fields("expectedVersion", 0), 409);
        var restored = request("POST", "/admin/users/" + employee + "/departure-reversal", adminToken, fields("expectedVersion", 1), 200);
        assertEquals("IN_SERVICE", restored.get("employmentStatus"));
        assertEquals("ACTIVE", restored.get("status"));
        assertEquals(lead, restored.get("supervisorUserId"));
        assertNull(restored.get("departureDate"));
        request("GET", "/me", employeeToken, null, 401);
        assertNotNull(login("employee"));
        var history = items(request("GET", "/admin/users/" + employee + "/personnel-changes", adminToken, null, 200));
        assertEquals(2, history.size());
        assertEquals(1, items(request("GET", "/admin/operation-logs?module=PERSONNEL&action=DEPARTURE_REVERSAL", adminToken, null, 200)).size());

        var disabled = personnelPatch(peer, 0, List.of("EMPLOYEE"));
        disabled.put("status", "DISABLED");
        request("PATCH", "/admin/users/" + peer, adminToken, disabled, 200);
        request("POST", "/admin/users/" + peer + "/departure", adminToken,
                fields("expectedVersion", 1, "departureDate", today.toString()), 200);
        var disabledAgain = request("POST", "/admin/users/" + peer + "/departure-reversal", adminToken, fields("expectedVersion", 2), 200);
        assertEquals("IN_SERVICE", disabledAgain.get("employmentStatus"));
        assertEquals("DISABLED", disabledAgain.get("status"));
    }

    @Test
    void administratorRenamesLoginWithoutChangingIdentityPasswordProfileOrBusinessRelations() throws Exception {
        var task = createTask(employeeToken, "PERSONAL", List.of());
        var journal = journal(employeeToken, today, 1);
        var before = new LinkedHashMap<>(db.entity("app_user", enterprise, employee));
        var beforeRoles = db.rows("SELECT * FROM user_role WHERE enterprise_id=? AND user_id=?", enterprise, employee);
        var taskBefore = db.entity("task", enterprise, str(task, "id"));
        var journalBefore = db.entity("work_log", enterprise, str(journal, "id"));
        var patch = personnelPatch(employee, 0, List.of("EMPLOYEE"));
        patch.put("loginName", "zhang.san");
        var edited = request("PATCH", "/admin/users/" + employee, adminToken, patch, 200);
        assertEquals(employee, edited.get("id"));
        assertEquals("zhang.san", edited.get("loginName"));
        assertFalse(edited.containsKey("passwordHash"));
        var after = new LinkedHashMap<>(db.entity("app_user", enterprise, employee));
        assertEquals(1, number(after, "version"));
        for (String key : List.of("login_name", "version")) { before.remove(key); after.remove(key); }
        assertEquals(before, after);
        assertEquals(beforeRoles, db.rows("SELECT * FROM user_role WHERE enterprise_id=? AND user_id=?", enterprise, employee));
        assertEquals(taskBefore, db.entity("task", enterprise, str(task, "id")));
        assertEquals(journalBefore, db.entity("work_log", enterprise, str(journal, "id")));
        assertEquals(employee, request("GET", "/me", login("zhang.san"), null, 200).get("id"));
        assertEquals(employee, request("GET", "/me", employeeToken, null, 200).get("id"));
        request("GET", "/tasks/" + task.get("id"), employeeToken, null, 200);
        request("GET", "/work-logs/" + journal.get("id"), employeeToken, null, 200);
        request("POST", "/auth/login", null, fields("enterpriseDomain", domain,
                "loginName", "employee", "password", PASSWORD), 401);
        assertEquals(employee, items(request("GET", "/admin/users?q=zhang.san", adminToken, null, 200)).getFirst().get("id"));
    }

    @Test
    void omittedNullAndUnchangedLoginNamesPreserveLegacyUpdates() throws Exception {
        request("PATCH", "/admin/users/" + employee, adminToken,
                personnelPatch(employee, 0, List.of("EMPLOYEE")), 200);
        var patch = personnelPatch(employee, 1, List.of("EMPLOYEE", "ADMIN"));
        patch.put("loginName", null);
        request("PATCH", "/admin/users/" + employee, adminToken, patch, 200);
        patch = personnelPatch(employee, 2, List.of("EMPLOYEE"));
        patch.put("loginName", "employee");
        request("PATCH", "/admin/users/" + employee, adminToken, patch, 200);
        assertEquals("employee", db.entity("app_user", enterprise, employee).get("login_name"));
        assertNotNull(login("employee"));
        assertEquals("VERSION_CONFLICT", request("PATCH", "/admin/users/" + employee,
                adminToken, patch, 409).get("code"));
    }

    @Test
    void invalidDuplicateAndStaleLoginRenamesLeaveTheWholeAccountUntouched() throws Exception {
        var before = db.entity("app_user", enterprise, employee);
        var rolesBefore = db.rows("SELECT * FROM user_role WHERE enterprise_id=? AND user_id=?", enterprise, employee);
        for (String value : List.of("", "   ", "\t\n", "\u2003", " zhang.san", "zhang.san ", "\u2003zhang.san", "x".repeat(129), "peer")) {
            var patch = personnelPatch(employee, 0, List.of("EMPLOYEE", "ADMIN"));
            patch.put("displayName", "Must not save"); patch.put("loginName", value);
            var error = request("PATCH", "/admin/users/" + employee, adminToken, patch, value.equals("peer") ? 409 : 422);
            assertEquals(value.equals("peer") ? "LOGIN_NAME_TAKEN" : "VALIDATION_FAILED", error.get("code"));
            if (!value.equals("peer")) assertTrue(error.get("fieldErrors").toString().contains("loginName"));
            assertEquals(before, db.entity("app_user", enterprise, employee));
            assertEquals(rolesBefore, db.rows("SELECT * FROM user_role WHERE enterprise_id=? AND user_id=?", enterprise, employee));
        }
        var valid = personnelPatch(employee, 0, List.of("EMPLOYEE")); valid.put("loginName", "x".repeat(128));
        request("PATCH", "/admin/users/" + employee, adminToken, valid, 200);
        valid.put("loginName", "peer");
        assertEquals("VERSION_CONFLICT", request("PATCH", "/admin/users/" + employee, adminToken, valid, 409).get("code"));
    }

    @Test
    void loginRenameIsAdministratorOnlyAndEnterpriseScoped() throws Exception {
        var patch = personnelPatch(employee, 0, List.of("EMPLOYEE")); patch.put("loginName", "local.new");
        request("PATCH", "/admin/users/" + employee, employeeToken, patch, 403);
        request("PATCH", "/admin/users/" + employee, managerToken, patch, 403);
        request("PATCH", "/admin/users/" + employee, null, patch, 401);
        var other = request("POST", "/admin/enterprise-initializations", null,
                fields("loginDomain", "rename-" + UUID.randomUUID(), "name", "Other", "businessTimezone", "UTC",
                        "adminLoginName", "foreign.login", "adminPassword", PASSWORD, "adminDisplayName", "Other admin"),
                201, "X-Bootstrap-Token", "integration-tests-only-bootstrap");
        String otherId = str(other, "adminUserId");
        var otherBefore = db.entity("app_user", str(other, "id"), otherId);
        request("PATCH", "/admin/users/" + otherId, adminToken, patch, 404);
        var otherLogin = request("POST", "/auth/login", null, fields("enterpriseDomain", other.get("loginDomain"),
                "loginName", "foreign.login", "password", PASSWORD), 200);
        request("PATCH", "/admin/users/" + employee, str(otherLogin, "accessToken"), patch, 404);
        patch.put("loginName", "foreign.login");
        request("PATCH", "/admin/users/" + employee, adminToken, patch, 200);
        assertEquals(otherBefore, db.entity("app_user", str(other, "id"), otherId));
        assertNotNull(login("foreign.login"));
    }

    @Test
    void renamedAdministratorKeepsSessionAndLastAdminProtection() throws Exception {
        var patch = personnelPatch(admin, 0, List.of("ADMIN")); patch.put("loginName", "guanliyuan");
        request("PATCH", "/admin/users/" + admin, adminToken, patch, 200);
        request("GET", "/admin/users", adminToken, null, 200);
        assertEquals(admin, request("GET", "/me", login("guanliyuan"), null, 200).get("id"));
        patch = personnelPatch(admin, 1, List.of("EMPLOYEE")); patch.put("loginName", "must.not.save");
        assertEquals("LAST_ADMIN_REQUIRED", request("PATCH", "/admin/users/" + admin, adminToken, patch, 409).get("code"));
        assertEquals("guanliyuan", db.entity("app_user", enterprise, admin).get("login_name"));
    }

    @Test
    void concurrentRenamesOfOneAccountRejectTheStaleVersion() throws Exception {
        var first = personnelPatch(employee, 0, List.of("EMPLOYEE")); first.put("loginName", "rename.one");
        var second = personnelPatch(employee, 0, List.of("EMPLOYEE")); second.put("loginName", "rename.two");
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> { start.await(); return raw("PATCH", "/admin/users/" + employee, adminToken, first); });
            var b = executor.submit(() -> { start.await(); return raw("PATCH", "/admin/users/" + employee, adminToken, second); });
            start.countDown();
            var results = List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
            assertEquals(List.of(200, 409), results.stream().map(Result::status).sorted().toList());
            assertTrue(results.stream().filter(r -> r.status() == 409).findFirst().orElseThrow().body().contains("VERSION_CONFLICT"));
        }
        assertEquals(1, number(db.entity("app_user", enterprise, employee), "version"));
    }

    @Test
    void concurrentAccountsClaimingOneLoginNameDoNotPartiallyUpdateTheLoser() throws Exception {
        var first = personnelPatch(employee, 0, List.of("EMPLOYEE")); first.put("loginName", "shared.login");
        var second = personnelPatch(peer, 0, List.of("EMPLOYEE")); second.put("loginName", "shared.login");
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> { start.await(); return raw("PATCH", "/admin/users/" + employee, adminToken, first); });
            var b = executor.submit(() -> { start.await(); return raw("PATCH", "/admin/users/" + peer, adminToken, second); });
            start.countDown();
            var results = List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
            assertEquals(List.of(200, 409), results.stream().map(Result::status).sorted().toList());
            assertTrue(results.stream().filter(r -> r.status() == 409).findFirst().orElseThrow().body().contains("LOGIN_NAME_TAKEN"));
        }
        assertEquals(1, db.rows("SELECT id FROM app_user WHERE enterprise_id=? AND login_name='shared.login'", enterprise).size());
        assertEquals(1, number(db.entity("app_user", enterprise, employee), "version") + number(db.entity("app_user", enterprise, peer), "version"));
    }

    @Test
    void concurrentPersonnelCreatesRejectDuplicateIdentityNumbers() throws Exception {
        var first = personnelCommand("identity-first");
        var second = personnelCommand("identity-second");
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> { start.await(); return raw("POST", "/admin/users", adminToken, first); });
            var b = executor.submit(() -> { start.await(); return raw("POST", "/admin/users", adminToken, second); });
            start.countDown();
            var results = List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
            assertEquals(List.of(201, 409), results.stream().map(Result::status).sorted().toList());
            var rejected = results.stream().filter(r -> r.status() == 409).findFirst().orElseThrow();
            assertTrue(rejected.body().contains("ID_NUMBER_TAKEN"));
            assertFalse(rejected.body().contains((String) first.get("idNumber")));
        }
        assertEquals(1, db.rows("SELECT id FROM app_user WHERE enterprise_id=? AND id_number=?", enterprise, first.get("idNumber")).size());
    }

    @Test
    void personnelEditsRejectAnotherIdentityNumberAndPreserveHistoricalDuplicates() throws Exception {
        String peerIdentity = str(db.entity("app_user", enterprise, peer), "id_number");
        var patch = personnelPatch(employee, 0, List.of("EMPLOYEE"));
        patch.put("idNumber", peerIdentity);
        assertEquals("ID_NUMBER_TAKEN", request("PATCH", "/admin/users/" + employee, adminToken, patch, 409).get("code"));
        assertEquals(0, number(db.entity("app_user", enterprise, employee), "version"));

        db.update("UPDATE app_user SET id_number=? WHERE enterprise_id=? AND id=?", peerIdentity, enterprise, employee);
        patch.put("displayName", "Updated employee");
        var updated = request("PATCH", "/admin/users/" + employee, adminToken, patch, 200);
        assertEquals(peerIdentity, updated.get("idNumber"));
        assertEquals("Updated employee", updated.get("displayName"));
    }

    @Test
    void concurrentPhoneClaimsIgnoreFormattingAndPreventDuplicateEdits() throws Exception {
        var first = personnelCommand("phone-first");
        var second = personnelCommand("phone-second");
        first.put("phoneNumber", "+86 (021) 7777-1234");
        second.putAll(fields("phoneNumber", "86-021-7777-1234", "idNumber", "000000200001010888"));
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> { start.await(); return raw("POST", "/admin/users", adminToken, first); });
            var b = executor.submit(() -> { start.await(); return raw("POST", "/admin/users", adminToken, second); });
            start.countDown();
            var results = List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
            assertEquals(List.of(201, 409), results.stream().map(Result::status).sorted().toList());
            assertTrue(results.stream().anyMatch(result -> result.status() == 409 && result.body().contains("PHONE_NUMBER_TAKEN")));
        }
        var patch = personnelPatch(employee, 0, List.of("EMPLOYEE"));
        patch.put("phoneNumber", "8602177771234");
        assertEquals("PHONE_NUMBER_TAKEN", request("PATCH", "/admin/users/" + employee, adminToken, patch, 409).get("code"));
        assertEquals(0, number(db.entity("app_user", enterprise, employee), "version"));
    }

    @Test
    void personnelProfilePersistsLoginAndRoleEditsWithoutBusinessLeakage() throws Exception {
        var created = request("POST", "/admin/users", adminToken, personnelCommand("profile"), 201);
        String id = str(created, "id");
        assertEquals("FEMALE", created.get("gender"));
        assertEquals("11010119900101001X", created.get("idNumber"));
        assertEquals("+86 (010) 1234-5678", created.get("phoneNumber"));
        assertFalse(created.containsKey("passwordHash"));
        var profile = request("GET", "/me", login("profile"), null, 200);
        for (String key : List.of("gender", "idNumber", "phoneNumber", "passwordHash"))
            assertFalse(profile.containsKey(key));
        var patch = personnelPatch(id, 0, List.of("EMPLOYEE", "ADMIN"));
        patch.put("gender", null); patch.put("idNumber", null); patch.put("phoneNumber", null);
        var edited = request("PATCH", "/admin/users/" + id, adminToken, patch, 200);
        assertEquals(created.get("idNumber"), edited.get("idNumber"));
        assertEquals(created.get("phoneNumber"), edited.get("phoneNumber"));
        assertEquals(created.get("gender"), edited.get("gender"));
        request("PATCH", "/admin/users/" + id, adminToken, patch, 409);
        patch = personnelPatch(id, 1, List.of("EMPLOYEE"));
        patch.put("gender", "MALE"); patch.put("phoneNumber", "021-87654321");
        request("PATCH", "/admin/users/" + id, adminToken, patch, 200);
        var reloaded = items(request("GET", "/admin/users?q=profile", adminToken, null, 200)).getFirst();
        assertEquals("021-87654321", reloaded.get("phoneNumber"));
        assertEquals("MALE", reloaded.get("gender"));
        request("POST", "/admin/users", adminToken, personnelCommand("profile"), 409);
        assertEquals(1, db.rows("SELECT id FROM app_user WHERE enterprise_id=? AND login_name='profile'", enterprise).size());
        assertEquals(1, db.rows("SELECT role_code FROM user_role WHERE enterprise_id=? AND user_id=?", enterprise, id).size());
    }

    @Test
    void legacyProfileNullsAndInvalidPersonnelWritesAreAtomic() throws Exception {
        var legacy = items(request("GET", "/admin/users?q=admin", adminToken, null, 200)).getFirst();
        for (String key : List.of("gender", "idNumber", "phoneNumber")) {
            assertTrue(legacy.containsKey(key)); assertNull(legacy.get(key));
        }
        var edited = request("PATCH", "/admin/users/" + admin, adminToken,
                personnelPatch(admin, 0, List.of("ADMIN")), 200);
        assertNull(edited.get("idNumber"));
        for (String key : List.of("gender", "idNumber", "phoneNumber")) {
            var body = personnelCommand("missing-" + key); body.remove(key);
            request("POST", "/admin/users", adminToken, body, 422);
        }
        for (var invalid : List.of(fields("gender", "UNKNOWN"), fields("idNumber", "bad-id"),
                fields("phoneNumber", "(---)---"), fields("phoneNumber", "12345"))) {
            var body = personnelCommand("invalid"); body.putAll(invalid);
            request("POST", "/admin/users", adminToken, body, 422);
        }
        var body = personnelCommand("invalid-role"); body.put("roles", List.of("TEAM_LEAD", "INVALID"));
        request("POST", "/admin/users", adminToken, body, 422);
        assertTrue(db.rows("SELECT id FROM app_user WHERE enterprise_id=? AND (login_name LIKE 'missing-%' OR login_name IN ('invalid','invalid-role'))", enterprise).isEmpty());
        body = personnelPatch(employee, 0, List.of("ADMIN")); body.put("idNumber", "invalid");
        request("PATCH", "/admin/users/" + employee, adminToken, body, 422);
        assertEquals(0, number(db.entity("app_user", enterprise, employee), "version"));
        assertEquals(List.of("EMPLOYEE"), db.rows("SELECT role_code FROM user_role WHERE enterprise_id=? AND user_id=?", enterprise, employee).stream().map(r -> str(r,"role_code")).toList());
    }

    @Test
    void leafOrganizationConversionKeepsIdAndEnforcesHierarchyVersionsAndRoles() throws Exception {
        String leaf = createOrg("Leaf", "DEPARTMENT", root);
        var converted = request("PATCH", "/admin/org-units/" + leaf, adminToken,
                fields("expectedVersion", 0, "name", "Leaf team", "kind", "TEAM", "parentId", department), 200);
        assertEquals(leaf, converted.get("id")); assertEquals("TEAM", converted.get("kind"));
        request("PATCH", "/admin/org-units/" + leaf, adminToken,
                fields("expectedVersion", 0, "name", "Stale", "kind", "DEPARTMENT", "parentId", root), 409);
        request("PATCH", "/admin/org-units/" + leaf, adminToken,
                fields("expectedVersion", 1, "name", "Leaf", "kind", "DEPARTMENT", "parentId", root), 200);
        request("PATCH", "/admin/org-units/" + root, adminToken,
                fields("expectedVersion", 0, "name", "No", "kind", "DEPARTMENT", "parentId", department), 422);
        request("PATCH", "/admin/org-units/" + department, adminToken,
                fields("expectedVersion", 0, "name", "No", "kind", "TEAM", "parentId", leaf), 422);
        createUser("leaf-manager", leaf, founder, List.of("DEPARTMENT_MANAGER"));
        request("PATCH", "/admin/org-units/" + leaf, adminToken,
                fields("expectedVersion", 2, "name", "No", "kind", "TEAM", "parentId", department), 422);
        request("PATCH", "/admin/org-units/" + team, adminToken,
                fields("expectedVersion", 0, "name", "No", "kind", "DEPARTMENT", "parentId", root), 422);
        request("POST", "/admin/org-units", adminToken,
                fields("name", "Nested department", "kind", "DEPARTMENT", "parentId", department), 422);
        assertEquals("DEPARTMENT", db.entity("org_unit", enterprise, leaf).get("kind"));
    }

    @Test
    void deleteEmptyOrganizationsRequiresCurrentVersionAndPreservesOtherRecords() throws Exception {
        String emptyDepartment = createOrg("Disposable department", "DEPARTMENT", root);
        String emptyTeam = createOrg("Disposable team", "TEAM", emptyDepartment);
        String path = "/admin/org-units/" + emptyTeam;
        assertEquals("VERSION_CONFLICT", request("DELETE", path, adminToken, fields("expectedVersion", 1), 409).get("code"));
        request("DELETE", path, adminToken, fields(), 422);
        request("DELETE", path, adminToken, fields("expectedVersion", -1), 422);
        request("DELETE", path, adminToken, null, 400);
        request("DELETE", path, adminToken, fields("expectedVersion", 0), 204);
        request("DELETE", path, adminToken, fields("expectedVersion", 0), 404);
        request("DELETE", "/admin/org-units/" + emptyDepartment, adminToken, fields("expectedVersion", 0), 204);
        assertEquals(3, items(request("GET", "/admin/org-units", adminToken, null, 200)).size());
        assertEquals(team, db.entity("app_user", enterprise, employee).get("org_unit_id"));
    }

    @Test
    void deleteOrganizationRefusesRootChildrenAndAllAssignedAccounts() throws Exception {
        assertEquals("ORG_ROOT_DELETE_FORBIDDEN", request("DELETE", "/admin/org-units/" + root, adminToken, fields("expectedVersion", 0), 409).get("code"));
        assertEquals("ORG_HAS_CHILDREN", request("DELETE", "/admin/org-units/" + department, adminToken, fields("expectedVersion", 0), 409).get("code"));
        assertEquals("ORG_HAS_MEMBERS", request("DELETE", "/admin/org-units/" + team, adminToken, fields("expectedVersion", 0), 409).get("code"));
        String leaf = createOrg("Disabled account department", "DEPARTMENT", root);
        String disabled = createUser("disabled-delete", leaf, founder, List.of("DEPARTMENT_MANAGER"));
        db.update("UPDATE app_user SET status='DISABLED' WHERE id=?", disabled);
        assertEquals("ORG_HAS_MEMBERS", request("DELETE", "/admin/org-units/" + leaf, adminToken, fields("expectedVersion", 0), 409).get("code"));
        assertNotNull(db.entity("org_unit", enterprise, leaf));
    }

    @Test
    void deleteOrganizationRequiresAdminAndHidesForeignEnterpriseUnits() throws Exception {
        String leaf = createOrg("Private leaf", "DEPARTMENT", root);
        String path = "/admin/org-units/" + leaf;
        request("DELETE", path, null, fields("expectedVersion", 0), 401);
        request("DELETE", path, employeeToken, fields("expectedVersion", 0), 403);
        request("DELETE", path, founderToken, fields("expectedVersion", 0), 403);
        var other = request("POST", "/admin/enterprise-initializations", null,
                fields("loginDomain", "delete-other-" + UUID.randomUUID(), "name", "Other", "adminLoginName", "admin", "adminPassword", PASSWORD, "adminDisplayName", "Admin"),
                201, "X-Bootstrap-Token", "integration-tests-only-bootstrap");
        String otherToken = (String) request("POST", "/auth/login", null,
                fields("enterpriseDomain", other.get("loginDomain"), "loginName", "admin", "password", PASSWORD), 200).get("accessToken");
        assertEquals("RESOURCE_NOT_FOUND", request("DELETE", path, otherToken, fields("expectedVersion", 0), 404).get("code"));
        assertNotNull(db.entity("org_unit", enterprise, leaf));
    }

    @Test
    void concurrentOrganizationDeletionAndChildCreationPreserveHierarchy() throws Exception {
        String leaf = createOrg("Concurrent deletion", "DEPARTMENT", root);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var deletion = executor.submit(() -> { start.await(); return raw("DELETE", "/admin/org-units/" + leaf, adminToken, fields("expectedVersion", 0)); });
            var creation = executor.submit(() -> { start.await(); return raw("POST", "/admin/org-units", adminToken, fields("name", "Concurrent child", "kind", "TEAM", "parentId", leaf)); });
            start.countDown();
            int removed = deletion.get(20, TimeUnit.SECONDS).status();
            int created = creation.get(20, TimeUnit.SECONDS).status();
            assertTrue((removed == 204 && created == 404) || (removed == 409 && created == 201), removed + "/" + created);
            assertEquals(removed == 204, db.rows("SELECT id FROM org_unit WHERE enterprise_id=? AND id=?", enterprise, leaf).isEmpty());
            assertEquals(removed == 204, db.rows("SELECT id FROM org_unit WHERE enterprise_id=? AND parent_id=?", enterprise, leaf).isEmpty());
        }
    }

    @Test
    void concurrentOrganizationDeletionAndPersonnelTransferPreserveMembership() throws Exception {
        String targetTeam = createOrg("Concurrent transfer", "TEAM", department);
        var patch = personnelPatch(employee, 0, List.of("EMPLOYEE"));
        patch.put("orgUnitId", targetTeam);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var deletion = executor.submit(() -> { start.await(); return raw("DELETE", "/admin/org-units/" + targetTeam, adminToken, fields("expectedVersion", 0)); });
            var transfer = executor.submit(() -> { start.await(); return raw("PATCH", "/admin/users/" + employee, adminToken, patch); });
            start.countDown();
            int removed = deletion.get(20, TimeUnit.SECONDS).status();
            int moved = transfer.get(20, TimeUnit.SECONDS).status();
            assertTrue((removed == 204 && moved == 404) || (removed == 409 && moved == 200), removed + "/" + moved);
            assertEquals(removed == 204 ? team : targetTeam, db.entity("app_user", enterprise, employee).get("org_unit_id"));
        }
    }

    @Test
    void adminResetsEmployeePasswordAndRevokesEveryOldSessionWithoutChangingProfile() throws Exception {
        String secondSession = login("employee");
        var before = db.entity("app_user", enterprise, employee);
        var result = request("POST", "/admin/users/" + employee + "/password-reset", adminToken,
                fields("expectedVersion", 0, "newPassword", "Employee-new-password"), 200);
        assertEquals(employee, result.get("id"));
        assertEquals(1, ((Number) result.get("version")).intValue());
        assertFalse(result.containsKey("passwordHash")); assertFalse(result.containsKey("password")); assertFalse(result.containsKey("newPassword"));
        var after = db.entity("app_user", enterprise, employee);
        for (String key : List.of("display_name", "login_name", "org_unit_id", "supervisor_user_id", "job_title", "gender", "id_number", "phone_number", "status"))
            assertEquals(before.get(key), after.get(key), key);
        request("GET", "/me", employeeToken, null, 401);
        request("GET", "/me", secondSession, null, 401);
        request("GET", "/me", peerToken, null, 200);
        request("GET", "/me", adminToken, null, 200);
        request("POST", "/auth/login", null, fields("enterpriseDomain", domain, "loginName", "employee", "password", PASSWORD), 401);
        request("POST", "/auth/login", null, fields("enterpriseDomain", domain, "loginName", "employee", "password", "Employee-new-password"), 200);
    }

    @Test
    void employeePasswordResetEnforcesAuthorityScopeVersionAndPasswordBounds() throws Exception {
        String path = "/admin/users/" + employee + "/password-reset";
        var command = fields("expectedVersion", 0, "newPassword", "Employee-new-password");
        request("POST", path, null, command, 401);
        request("POST", path, employeeToken, command, 403);
        request("POST", path, founderToken, command, 403);
        assertEquals("ADMIN_PASSWORD_RESET_FORBIDDEN", request("POST", "/admin/users/" + admin + "/password-reset", adminToken, command, 403).get("code"));
        request("POST", path, adminToken, fields("expectedVersion", 9, "newPassword", "Employee-new-password"), 409);
        request("POST", path, adminToken, fields("newPassword", "Employee-new-password"), 422);
        request("POST", path, adminToken, fields("expectedVersion", -1, "newPassword", "Employee-new-password"), 422);
        request("POST", path, adminToken, fields("expectedVersion", 0, "newPassword", "short"), 422);
        request("POST", path, adminToken, fields("expectedVersion", 0, "newPassword", "密".repeat(25)), 422);
        request("POST", "/admin/users/" + UUID.randomUUID() + "/password-reset", adminToken, command, 404);
        var other = request("POST", "/admin/enterprise-initializations", null,
                fields("loginDomain", "reset-other-" + UUID.randomUUID(), "name", "Other", "adminLoginName", "admin", "adminPassword", PASSWORD, "adminDisplayName", "Admin"),
                201, "X-Bootstrap-Token", "integration-tests-only-bootstrap");
        String otherToken = (String) request("POST", "/auth/login", null, fields("enterpriseDomain", other.get("loginDomain"), "loginName", "admin", "password", PASSWORD), 200).get("accessToken");
        request("POST", path, otherToken, command, 404);
        assertEquals(0, number(db.entity("app_user", enterprise, employee), "version"));
        request("GET", "/me", employeeToken, null, 200);
    }

    @Test
    void concurrentEmployeePasswordResetsAllowOnlyOneCurrentVersion() throws Exception {
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> { start.await(); return raw("POST", "/admin/users/" + employee + "/password-reset", adminToken, fields("expectedVersion", 0, "newPassword", "Employee-password-one")); });
            var second = executor.submit(() -> { start.await(); return raw("POST", "/admin/users/" + employee + "/password-reset", adminToken, fields("expectedVersion", 0, "newPassword", "Employee-password-two")); });
            start.countDown();
            assertEquals(List.of(200, 409), List.of(first.get(20, TimeUnit.SECONDS).status(), second.get(20, TimeUnit.SECONDS).status()).stream().sorted().toList());
        }
        assertEquals(1, number(db.entity("app_user", enterprise, employee), "version"));
    }

    @Test
    void concurrentOrganizationConversionAndManagerPromotionPreserveRoleKindInvariant() throws Exception {
        String leaf = createOrg("Concurrent leaf", "DEPARTMENT", root);
        String member = createUser("concurrent-member", team, founder, List.of("EMPLOYEE"));
        db.update("UPDATE app_user SET org_unit_id=? WHERE enterprise_id=? AND id=?", leaf, enterprise, member);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var conversion = executor.submit(() -> { start.await(); return raw("PATCH", "/admin/org-units/"+leaf, adminToken,
                    fields("expectedVersion", 0, "name", "Concurrent leaf", "kind", "TEAM", "parentId", department)); });
            var promotion = executor.submit(() -> { start.await(); return raw("PATCH", "/admin/users/"+member, adminToken,
                    personnelPatch(member, 0, List.of("DEPARTMENT_MANAGER"))); });
            start.countDown();
            var statuses = List.of(conversion.get(20, TimeUnit.SECONDS).status(), promotion.get(20, TimeUnit.SECONDS).status()).stream().sorted().toList();
            assertEquals(List.of(200, 422), statuses);
        }
        String kind = str(db.entity("org_unit", enterprise, leaf), "kind");
        boolean managerRole = !db.rows("SELECT role_code FROM user_role WHERE enterprise_id=? AND user_id=? AND role_code='DEPARTMENT_MANAGER'", enterprise, member).isEmpty();
        assertEquals("DEPARTMENT".equals(kind), managerRole);
    }

    @Test
    void pureAdministratorCannotProvisionCompaniesOrAccessBusinessAndEmployeesCannotCreateAccounts() throws Exception {
        var body = fields("loginDomain", "denied-"+UUID.randomUUID(), "name", "Denied", "adminLoginName", "admin", "adminPassword", PASSWORD, "adminDisplayName", "Admin");
        request("POST", "/admin/enterprise-initializations", adminToken, body, 403);
        assertTrue(db.rows("SELECT id FROM enterprise WHERE login_domain=?", body.get("loginDomain")).isEmpty());
        request("POST", "/admin/users", employeeToken, personnelCommand("denied"), 403);
        request("POST", "/admin/users", null, personnelCommand("denied"), 401);
        for (String path : List.of("/tags", "/tasks", "/work-logs", "/statistics"))
            request("GET", path, adminToken, null, 403);
        request("POST", "/tags", adminToken, fields("name", "No", "colorHex", "#123456"), 403);
        var tag = request("POST", "/tags", founderToken, fields("name", "Business", "colorHex", "#123456"), 201);
        request("PATCH", "/tags/"+tag.get("id"), adminToken, fields("expectedVersion", 0, "name", "No"), 403);
        request("DELETE", "/tags/"+tag.get("id"), adminToken, null, 403);
        assertEquals(false, ((Map<?,?>)request("GET", "/me", adminToken, null, 200).get("capabilities")).get("createTags"));
    }

    @Test
    void rejectedPublicationCanBeCopiedToNewTaskWithoutChangingOldReview() throws Exception {
        var first=createTask(employeeToken,"PERSONAL",List.of(employee));
        reviewDecision(leadToken,first,"REJECT");
        String oldId=str(first,"id"), reviewId=str(first,"reviewId");
        var originalReview=request("GET","/task-reviews/"+reviewId,employeeToken,null,200);
        var command=taskBody("PERSONAL",List.of(employee),List.of(),null);
        command.put("title","Corrected new task");
        String key=UUID.randomUUID().toString();
        var replacement=request("POST","/tasks",employeeToken,command,201,"Idempotency-Key",key);
        assertNotEquals(oldId,replacement.get("id"));
        assertNotEquals(reviewId,replacement.get("reviewId"));
        assertEquals("PENDING",replacement.get("reviewStatus"));
        assertEquals(replacement.get("id"),request("POST","/tasks",employeeToken,command,201,"Idempotency-Key",key).get("id"));
        assertEquals(originalReview,request("GET","/task-reviews/"+reviewId,employeeToken,null,200));
        assertEquals("REJECTED",request("GET","/tasks/"+oldId,employeeToken,null,200).get("reviewStatus"));
        request("GET","/task-reviews/"+reviewId,peerToken,null,404);
        reviewDecision(leadToken,replacement,"APPROVE");
        assertEquals("APPROVED",request("GET","/tasks/"+replacement.get("id"),employeeToken,null,200).get("reviewStatus"));
        assertEquals("REJECTED",request("GET","/task-reviews/"+reviewId,employeeToken,null,200).get("decision"));
    }

    @Test
    void taskKindEditUsesProposedRecipientsAndCompanyPublicationStaysRestricted() throws Exception {
        var task=createTask(leadToken,"PERSONAL",List.of(lead));
        reviewDecision(managerToken,task,"APPROVE");
        String id=str(task,"id");
        var before=request("GET","/tasks/"+id,leadToken,null,200);
        var change=revision(((Number)before.get("version")).longValue(),"Converted delegation");
        change.put("kind","DELEGATED"); change.put("recipientIds",List.of(peer));
        change.put("companyWide",true);
        request("PATCH","/tasks/"+id,leadToken,change,403);
        change.put("companyWide",false);
        var pending=request("PATCH","/tasks/"+id,leadToken,change,200);
        assertEquals("PERSONAL",pending.get("kind"));
        request("POST","/task-reviews/"+pending.get("pendingEditReviewId")+"/decision",managerToken,fields("expectedVersion",0,"decision","APPROVE"),200);
        var changed=request("GET","/tasks/"+id,leadToken,null,200);
        assertEquals("DELEGATED",changed.get("kind"));
        assertEquals("Converted delegation",changed.get("title"));
        assertEquals(false,changed.get("companyWide"));
        request("GET","/tasks/"+id,peerToken,null,200);
    }

    @Test
    void participantEditWaitsForApprovalAndPreservesRetiredHistory() throws Exception {
        var task = createTask(leadToken, "DELEGATED", List.of(employee));
        reviewDecision(managerToken, task, "APPROVE");
        String id = str(task,"id");
        var before = request("GET","/tasks/"+id,leadToken,null,200);
        assertEquals("employee", ((Map<?,?>)((List<?>)before.get("authorizedAssignments")).getFirst()).get("recipientName"));
        String oldAssignment = assignment(id,employee);
        var change = revision(((Number)before.get("version")).longValue(),"Changed delegation");
        change.put("recipientIds",List.of(peer));
        var proposed = request("PATCH","/tasks/"+id,leadToken,change,200);
        assertEquals(before.get("title"),proposed.get("title"));
        assertEquals(true,db.entity("task_assignment",enterprise,oldAssignment).get("current_member"));
        String review = str(proposed,"pendingEditReviewId");
        request("POST","/task-reviews/"+review+"/decision",managerToken,fields("expectedVersion",0,"decision","APPROVE"),200);
        var changed = request("GET","/tasks/"+id,leadToken,null,200);
        assertEquals("Changed delegation",changed.get("title"));
        assertEquals(false,db.entity("task_assignment",enterprise,oldAssignment).get("current_member"));
        request("PATCH","/task-assignments/"+oldAssignment+"/status",employeeToken,
                fields("expectedVersion",db.entity("task_assignment",enterprise,oldAssignment).get("version"),"workStatus","IN_PROGRESS"),404);
        request("GET","/tasks/"+id,employeeToken,null,404);
        request("GET","/tasks/"+id,peerToken,null,200);
        assertEquals("ACTIVE",db.entity("task_assignment",enterprise,assignment(id,peer)).get("execution_status"));
        assertEquals("APPROVED",request("GET","/task-reviews/"+review,leadToken,null,200).get("decision"));
    }

    @Test
    void repeatedEditsRequireSuperiorApprovalBeforeChangingOccurrences() throws Exception {
        var first=recurringFixture(employeeToken);
        request("POST","/task-reviews/"+first.get("reviewId")+"/decision",leadToken,fields("expectedVersion",0,"decision","APPROVE"),200);
        var rows=recurringScopeRows(employeeToken,str(first,"id"));
        var selected=rows.stream().filter(t->t.get("id").equals(first.get("id"))).findFirst().orElseThrow();
        var change=revision(((Number)selected.get("version")).longValue(),"Proposed repeated edit");
        change.put("startDate",selected.get("startDate")); change.put("endDate",selected.get("endDate"));
        request("POST","/tasks/"+first.get("id")+"/scoped-edit",employeeToken,
                fields("scope","THIS_AND_FUTURE","task",change,"versions",recurringVersions(rows)),200);
        assertEquals(selected.get("title"),request("GET","/tasks/"+first.get("id"),employeeToken,null,200).get("title"));
        var edits=db.rows("SELECT * FROM task_review WHERE enterprise_id=? AND review_kind='EDIT' AND task_id IN (SELECT id FROM task WHERE enterprise_id=? AND series_id=?)",enterprise,enterprise,first.get("seriesId"));
        assertEquals(rows.size(),edits.size());
        for(var edit:edits) request("POST","/task-reviews/"+edit.get("id")+"/decision",leadToken,fields("expectedVersion",0,"decision","APPROVE"),200);
        assertEquals("Proposed repeated edit",request("GET","/tasks/"+first.get("id"),employeeToken,null,200).get("title"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void companyPanelContainsOnlyExplicitPublicTasksAndDoesNotGrantActions() throws Exception {
        var privateTask = createTask(founderToken, "DELEGATED", List.of(employee));
        var body = taskBody("DELEGATED", List.of(employee), List.of(), null);
        body.put("companyWide", true);
        var publicTask = request("POST", "/tasks", founderToken, body, 201);
        String publicId = str(publicTask, "id");
        for (String token : List.of(employeeToken, peerToken, leadToken, managerToken, founderToken)) {
            var panel = (Map<String,Object>) request("GET", "/dashboard", token, null, 200).get("companyTasks");
            assertEquals(List.of(publicId), items(panel).stream().map(t -> t.get("id")).toList());
        }
        var read = request("GET", "/tasks/" + publicId, peerToken, null, 200);
        assertEquals(true, read.get("companyWide"));
        // 全公司可见只放开只读：非执行人可看详情与执行人列表，但没有任何操作动作
        assertEquals(List.of(), read.get("allowedActions"));
        var peerView = taskAssignments(read);
        assertEquals(1, peerView.size());
        assertEquals(employee, str(peerView.getFirst(), "recipientUserId"));
        assertEquals(List.of(), peerView.getFirst().get("allowedActions"));
        // 全公司任务进入所有员工的任务列表（scope=mine）
        assertTrue(items(request("GET", "/tasks?scope=mine&limit=100", peerToken, null, 200)).stream()
                .anyMatch(t -> publicId.equals(t.get("id"))));
        request("GET", "/tasks/" + privateTask.get("id"), peerToken, null, 404);
        request("POST", "/tasks", leadToken, body, 403);
        body.put("kind", "PERSONAL");
        request("POST", "/tasks", founderToken, body, 403);
        var other = request("POST", "/admin/enterprise-initializations", null,
                fields("loginDomain", "public-other-" + UUID.randomUUID(), "name", "Other", "businessTimezone", "Asia/Shanghai",
                        "adminLoginName", "admin", "adminPassword", PASSWORD, "adminDisplayName", "Other admin"),
                201, "X-Bootstrap-Token", "integration-tests-only-bootstrap");
        String otherAdminToken = str(request("POST", "/auth/login", null, fields("accountIdentifier", "admin@" + other.get("loginDomain"), "password", PASSWORD), 200), "accessToken");
        var otherFounder = request("POST", "/admin/users", otherAdminToken,
                fields("loginName", "founder", "password", PASSWORD, "displayName", "Other founder",
                        "orgUnitId", other.get("rootOrgUnitId"), "roles", List.of("FOUNDER"),
                        "gender", "MALE", "idNumber", "11010119900101001X", "phoneNumber", "13800000000"), 201);
        String otherToken = str(request("POST", "/auth/login", null, fields("accountIdentifier", "founder@" + other.get("loginDomain"), "password", PASSWORD), 200), "accessToken");
        request("GET", "/tasks/" + publicId, otherToken, null, 404);
        var otherPanel = (Map<String,Object>) request("GET", "/dashboard", otherToken, null, 200).get("companyTasks");
        assertTrue(items(otherPanel).isEmpty());
        db.update("UPDATE task SET review_status='REJECTED' WHERE enterprise_id=? AND id=?", enterprise, publicId);
        var panel = (Map<String,Object>) request("GET", "/dashboard", peerToken, null, 200).get("companyTasks");
        assertTrue(items(panel).isEmpty());
        request("GET", "/tasks/" + publicId, peerToken, null, 404);
    }

    @Test
    void memberContactReturnsOnlyRealTelephoneAndReflectsUpdates() throws Exception {
        String path = "/users/" + employee + "/contact";
        String telephone = "+86 13800000123";
        db.update("UPDATE app_user SET phone_number=? WHERE enterprise_id=? AND id=?", telephone, enterprise, employee);
        var contact = request("GET", path, managerToken, null, 200);
        assertEquals(Set.of("id", "phoneNumber"), contact.keySet());
        assertEquals(employee, contact.get("id"));
        assertEquals(telephone, contact.get("phoneNumber"));
        assertEquals(contact, request("GET", path, leadToken, null, 200));
        assertEquals(contact, request("GET", path, founderToken, null, 200));
        var response = mvc.perform(MockMvcRequestBuilders.get("/api/v1" + path)
                .header("Authorization", "Bearer " + managerToken)).andReturn().getResponse();
        assertEquals(200, response.getStatus());
        assertTrue(response.getHeaders("Cache-Control").stream().anyMatch(value -> value.contains("no-store")));
        db.update("UPDATE app_user SET phone_number=NULL WHERE enterprise_id=? AND id=?", enterprise, employee);
        var empty = request("GET", path, managerToken, null, 200);
        assertTrue(empty.containsKey("phoneNumber"));
        assertNull(empty.get("phoneNumber"));
        db.update("UPDATE app_user SET phone_number=? WHERE enterprise_id=? AND id=?", "021-87654321", enterprise, employee);
        assertEquals("021-87654321", request("GET", path, managerToken, null, 200).get("phoneNumber"));
    }

    @Test
    void memberContactRejectsNonManagersAndUnavailableMembers() throws Exception {
        String path = "/users/" + employee + "/contact";
        request("GET", path, null, null, 401);
        for (String token : List.of(employeeToken, peerToken, adminToken))
            request("GET", path, token, null, 403);
        request("GET", "/users/" + founder + "/contact", managerToken, null, 404);
        request("GET", "/users/" + manager + "/contact", leadToken, null, 404);
        request("GET", "/users/" + manager + "/contact", managerToken, null, 404);
        request("GET", "/users/" + UUID.randomUUID() + "/contact", managerToken, null, 404);
        String otherDepartment = createOrg("Other department", "DEPARTMENT", root);
        String otherTeam = createOrg("Other team", "TEAM", otherDepartment);
        String outsider = createUser("outsider", otherTeam, founder, List.of("EMPLOYEE"));
        request("GET", "/users/" + outsider + "/contact", managerToken, null, 404);
        db.update("UPDATE app_user SET status='DISABLED' WHERE enterprise_id=? AND id=?", enterprise, employee);
        request("GET", path, managerToken, null, 404);
        var other = request("POST", "/admin/enterprise-initializations", null,
                fields("loginDomain", "contact-other-" + UUID.randomUUID(), "name", "Other enterprise",
                        "adminLoginName", "admin", "adminPassword", PASSWORD, "adminDisplayName", "Other admin"),
                201, "X-Bootstrap-Token", "integration-tests-only-bootstrap");
        request("GET", "/users/" + other.get("adminUserId") + "/contact", founderToken, null, 404);
    }

    @Test
    void memberContactRechecksScopeAfterOrganizationChange() throws Exception {
        String path = "/users/" + employee + "/contact";
        request("GET", path, managerToken, null, 200);
        String otherDepartment = createOrg("Moved department", "DEPARTMENT", root);
        db.update("UPDATE app_user SET org_unit_id=? WHERE enterprise_id=? AND id=?", otherDepartment, enterprise, employee);
        request("GET", path, managerToken, null, 404);
        request("GET", path, leadToken, null, 404);
        request("GET", path, founderToken, null, 200);
    }

    @Test
    void recipientCandidatesExposeStableDepartmentMetadataWithoutPersonnelSecrets() throws Exception {
        // 候选范围为全企业在职业务用户，逐页收集后按 id 校验团队成员元数据
        var seen = new LinkedHashMap<String, Map<String, Object>>();
        String cursor = null;
        do {
            var page =
                    request(
                            "GET",
                            "/tasks/recipient-candidates?scope=enterprise&limit=1"
                                    + (cursor == null ? "" : "&cursor=" + cursor),
                            managerToken,
                            null,
                            200);
            var pageItems = items(page);
            if (pageItems.isEmpty()) break;
            var value = pageItems.getFirst();
            seen.put((String) value.get("id"), value);
            for (String key : List.of("gender", "idNumber", "phoneNumber", "passwordHash"))
                assertFalse(value.containsKey(key));
            cursor = (String) page.get("nextCursor");
        } while (cursor != null);
        assertTrue(seen.keySet().containsAll(List.of(employee, lead, founder)));
        assertFalse(seen.containsKey(manager));
        var teamMember = seen.get(employee);
        assertEquals(department, teamMember.get("departmentId"));
        assertEquals("Department", teamMember.get("departmentName"));
        assertEquals(team, teamMember.get("orgUnitId"));
        assertEquals("Team", teamMember.get("organizationName"));
    }

    @Test
    void journalCreatedMoreThan24HoursAgoIsReadOnly() throws Exception {
        var old = journal(employeeToken, today.minusDays(1), 1);
        // 创建已超过 24 小时，与 work_date 无关
        db.update("UPDATE work_log SET published_at=? WHERE enterprise_id=? AND id=?",
                java.time.OffsetDateTime.now().minusDays(2), enterprise, str(old, "id"));
        assertEquals(List.of(), request("GET", "/work-logs/"+old.get("id"), employeeToken, null, 200).get("allowedActions"));
        assertEquals(List.of(), items(request("GET", "/work-logs?scope=mine", employeeToken, null, 200)).getFirst().get("allowedActions"));
        assertEquals("JOURNAL_EDIT_WINDOW_EXPIRED", request("PATCH", "/work-logs/"+old.get("id"), employeeToken, fields("expectedVersion", 0), 409).get("code"));
        assertEquals("JOURNAL_EDIT_WINDOW_EXPIRED", request("DELETE", "/work-logs/"+old.get("id"), employeeToken, null, 409).get("code"));
        assertEquals(0, number(db.entity("work_log", enterprise, str(old, "id")), "version"));
    }

    @SuppressWarnings("unchecked")
    @Test
    void workLogDatesListEveryJournalDateForTheOwner() throws Exception {
        journal(employeeToken, today, 1);
        journal(employeeToken, today.minusDays(2), 1);
        var mine = request("GET", "/work-logs/dates", employeeToken, null, 200);
        var dates = (List<String>) mine.get("items");
        assertTrue(dates.contains(today.toString()));
        assertTrue(dates.contains(today.minusDays(2).toString()));
        assertEquals(today.toString(), mine.get("businessToday"));
        // 只列本人：同事的日期不出现在我的日期集合里
        journal(peerToken, today.minusDays(1), 1);
        assertFalse(((List<String>) request("GET", "/work-logs/dates", employeeToken, null, 200).get("items"))
                .contains(today.minusDays(1).toString()));
    }

    @Test
    void journalsCreatedTodayStayEditableEvenForBackfilledDates() throws Exception {
        // 编辑窗口按创建时间：当天补交昨天/前天的日志，当天内仍可改可删
        for (int offset : List.of(-1, -2)) {
            var old = journal(employeeToken, today.plusDays(offset), 1);
            assertEquals(List.of("EDIT", "DELETE"), old.get("allowedActions"));
            var patched = request("PATCH", "/work-logs/"+old.get("id"), employeeToken, fields("expectedVersion", 0), 200);
            assertEquals(List.of("EDIT", "DELETE"), patched.get("allowedActions"));
            request("DELETE", "/work-logs/"+old.get("id"), employeeToken, null, 200);
            request("POST", "/work-logs", employeeToken, fields("workDate", today.plusDays(offset), "entries", List.of(fields("clientEntryKey", "x", "content", "Again"))), 201);
        }
        for (int offset : List.of(-3, 1)) {
            var rejected = request("POST", "/work-logs", employeeToken, fields("workDate", today.plusDays(offset), "entries", List.of(fields("clientEntryKey", "x", "content", "No"))), 422);
            assertEquals("JOURNAL_DATE_OUT_OF_RANGE", rejected.get("code"));
        }
        var current = journal(employeeToken, today, 1);
        assertEquals(List.of("EDIT", "DELETE"), current.get("allowedActions"));
        assertEquals(today.toString(), current.get("businessToday"));
        request("PATCH", "/work-logs/"+current.get("id"), employeeToken, fields("expectedVersion", 0, "upsertEntries", List.of(fields("entryId", entries(current).getFirst().get("entryId"), "content", "Same ID"))), 200);
        request("DELETE", "/work-logs/"+current.get("id"), employeeToken, null, 200);
    }


    @Test
    void journalEditWindowIgnoresCompanyTimezoneChanges() throws Exception {
        db.update("UPDATE enterprise SET business_timezone='Pacific/Kiritimati' WHERE id=?", enterprise);
        LocalDate companyToday = LocalDate.now(ZoneId.of("Pacific/Kiritimati"));
        var created = request("POST", "/work-logs", employeeToken,
                fields("workDate", companyToday, "entries", List.of(fields("clientEntryKey", "zone", "content", "Timezone boundary"))), 201);
        assertEquals(companyToday.toString(), created.get("businessToday"));
        // 切换时区不影响连续 24 小时窗口
        db.update("UPDATE enterprise SET business_timezone='Etc/GMT+12' WHERE id=?", enterprise);
        assertTrue(LocalDate.now(ZoneId.of("Etc/GMT+12")).isBefore(companyToday));
        assertEquals(List.of("EDIT", "DELETE"), request("GET", "/work-logs/"+created.get("id"), employeeToken, null, 200).get("allowedActions"));
        // Use a timestamp past the cutoff so database rounding cannot affect this integration assertion.
        db.update("UPDATE work_log SET published_at=? WHERE enterprise_id=? AND id=?",
                OffsetDateTime.now(ZoneId.of("Etc/GMT+12")).minusHours(24).minusMinutes(1), enterprise, str(created, "id"));
        assertEquals(List.of(), request("GET", "/work-logs/"+created.get("id"), employeeToken, null, 200).get("allowedActions"));
        request("PATCH", "/work-logs/"+created.get("id"), employeeToken, fields("expectedVersion", 0), 409);
        request("DELETE", "/work-logs/"+created.get("id"), employeeToken, null, 409);
        assertEquals(0, number(db.entity("work_log", enterprise, str(created, "id")), "version"));
    }

    @Test
    void backfilledJournalRemainsEditableAcrossMidnightOutsideCreationDateRange() throws Exception {
        // 选择当前正午附近的业务时区，保证 23 小时前属于前一天。
        int offset = 12 - java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC).getHour();
        var zone = java.time.ZoneOffset.ofHours(offset);
        db.update("UPDATE enterprise SET business_timezone=? WHERE id=?", zone.getId(), enterprise);
        var companyToday = LocalDate.now(zone);
        // 使用企业时区日期直接创建，避免 journal() 夹具按固定测试时区替换日期。
        var created = request("POST", "/work-logs", employeeToken,
                fields("workDate", companyToday.minusDays(2), "entries",
                        List.of(fields("clientEntryKey", "cross-midnight", "content", "Backfilled work"))), 201);
        var publishedAt = java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC).minusHours(23);
        // 模拟前一业务日补交前天日志，workDate 如今已在创建范围外。
        db.update("UPDATE work_log SET published_at=?,work_date=? WHERE enterprise_id=? AND id=?",
                publishedAt, companyToday.minusDays(3), enterprise, str(created, "id"));
        var before = db.entity("work_log", enterprise, str(created, "id")).get("published_at");
        assertEquals(List.of("EDIT", "DELETE"), request("GET", "/work-logs/"+created.get("id"), employeeToken, null, 200).get("allowedActions"));
        var listed = items(request("GET", "/work-logs?scope=mine", employeeToken, null, 200));
        assertEquals(List.of("EDIT", "DELETE"), listed.getFirst().get("allowedActions"));
        assertEquals(List.of(), request("GET", "/work-logs/"+created.get("id"), managerToken, null, 200).get("allowedActions"));
        var patched = request("PATCH", "/work-logs/"+created.get("id"), employeeToken,
                fields("expectedVersion", 0, "upsertEntries", List.of(fields("entryId", entries(created).getFirst().get("entryId"), "content", "Edited after midnight"))), 200);
        assertEquals(1, number(patched, "version"));
        assertEquals(before, db.entity("work_log", enterprise, str(created, "id")).get("published_at"));
        request("DELETE", "/work-logs/"+created.get("id"), employeeToken, null, 200);
    }

    @Test
    void approvedDelegationNotifiesEveryRecipientAndReadingIsIdempotent() throws Exception {
        var task = createTask(managerToken, "DELEGATED", List.of(employee, peer));
        reviewDecision(founderToken, task, "APPROVE");
        for (String token : List.of(employeeToken, peerToken)) {
            var list = items(request("GET", "/notifications", token, null, 200));
            assertEquals(1, list.size());
            assertEquals("NEW_TASK", list.getFirst().get("kind"));
            assertEquals(str(task, "id"), list.getFirst().get("taskId"));
            assertEquals(1, unread(token));
        }
        String id = str(items(request("GET", "/notifications", employeeToken, null, 200)).getFirst(), "id");
        request("POST", "/notifications/"+id+"/read", peerToken, null, 404);
        assertNotNull(request("POST", "/notifications/"+id+"/read", employeeToken, null, 200).get("readAt"));
        assertEquals(0, unread(employeeToken));
        request("POST", "/notifications/"+id+"/read", employeeToken, null, 200);
        assertEquals(0, unread(employeeToken));
        assertEquals(1, unread(peerToken));
    }

    @Test
    void pushInstallationsAreAccountBoundAndDeactivatedOnLogout() throws Exception {
        String installation = UUID.randomUUID().toString();
        request("POST", "/push-devices", adminToken,
                fields("installationId", installation, "registrationId", "jpush-registration-1"), 200);
        request("POST", "/push-devices", adminToken,
                fields("installationId", installation, "registrationId", "jpush-registration-2"), 200);
        assertEquals(1, db.rows("SELECT id FROM push_device WHERE installation_id=?", installation).size());
        assertEquals("jpush-registration-2", str(db.one("SELECT * FROM push_device WHERE installation_id=?", installation), "registration_id"));
        request("DELETE", "/push-devices/" + installation, peerToken, null, 404);
        request("POST", "/auth/logout", adminToken, null, 204);
        assertEquals(false, db.one("SELECT * FROM push_device WHERE installation_id=?", installation).get("active"));
    }

    @Test
    void reviewNotificationsCreateTransactionalPushDeliveriesForReviewerAndSubmitter() throws Exception {
        String reviewerInstallation = UUID.randomUUID().toString();
        String submitterInstallation = UUID.randomUUID().toString();
        request("POST", "/push-devices", leadToken,
                fields("installationId", reviewerInstallation, "registrationId", "reviewer-registration"), 200);
        request("POST", "/push-devices", employeeToken,
                fields("installationId", submitterInstallation, "registrationId", "submitter-registration"), 200);
        var task = createTask(employeeToken, "PERSONAL", List.of());
        var reviewerNote = items(request("GET", "/notifications?limit=100", leadToken, null, 200)).stream()
                .filter(note -> "REVIEW_REQUEST".equals(note.get("eventType"))).findFirst().orElseThrow();
        assertEquals("NEW_TASK", reviewerNote.get("kind"));
        assertEquals(false, reviewerNote.get("resolved"));
        assertEquals(1, db.rows("SELECT id FROM notification_push_delivery WHERE notification_id=?", reviewerNote.get("id")).size());
        reviewDecision(leadToken, task, "REJECT");
        // 审批完成后，审批人的「审批申请」提醒标记为已处理（客户端据此处隐藏「查看待审批」）
        assertEquals(true, items(request("GET", "/notifications?limit=100", leadToken, null, 200)).stream()
                .filter(note -> "REVIEW_REQUEST".equals(note.get("eventType"))).findFirst().orElseThrow().get("resolved"));
        var submitterNote = items(request("GET", "/notifications?limit=100", employeeToken, null, 200)).stream()
                .filter(note -> "REVIEW_RESULT".equals(note.get("eventType"))).findFirst().orElseThrow();
        assertEquals("STATUS", submitterNote.get("kind"));
        assertEquals(1, db.rows("SELECT id FROM notification_push_delivery WHERE notification_id=?", submitterNote.get("id")).size());
        assertEquals("REJECTED", db.entity("task", enterprise, str(task, "id")).get("review_status"));
    }

    @Test
    void progressAndAcceptanceNotifyCreatorAndRecipientWithoutDuplicates() throws Exception {
        var task = createTask(managerToken, "DELEGATED", List.of(employee));
        reviewDecision(founderToken, task, "APPROVE");
        String taskId = str(task, "id");
        String assignmentId = assignment(taskId, employee);
        request("POST", "/task-assignments/"+assignmentId+"/progress-records", employeeToken,
                fields("expectedVersion", 1, "progressPercent", 50), 201);
        assertEquals(1, countKind(managerToken, "STATUS"));
        request("POST", "/task-assignments/"+assignmentId+"/progress-records", employeeToken,
                fields("expectedVersion", 2, "progressPercent", 50), 201);
        assertEquals(1, countKind(managerToken, "STATUS"));
        var submitted = request("POST", "/task-assignments/"+assignmentId+"/completion-requests", employeeToken,
                fields("expectedVersion", 3, "note", "done"), 201);
        assertEquals(2, countKind(managerToken, "STATUS"));
        var completion = (Map<String, Object>) submitted.get("request");
        request("POST", "/task-completion-requests/"+str(completion, "id")+"/decision", managerToken,
                fields("expectedVersion", 0, "decision", "ACCEPT"), 200);
        assertEquals(3, countKind(employeeToken, "STATUS"));
        assertEquals(3, countKind(managerToken, "STATUS"));
    }

    @Test
    void deadlineScanNotifiesPendingWorkOnlyAndNeverRepeats() throws Exception {
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        LocalTime now = LocalTime.now(zone);
        LocalDate end = LocalDate.now(zone);
        int endMinute = 23 * 60 + 59;
        // 深夜运行时把截止时刻放到次日凌晨，保证仍落在未来 24 小时窗口内
        if (now.isAfter(LocalTime.of(22, 0))) {
            end = end.plusDays(1);
            endMinute = 30;
        }
        var delegated = createTask(managerToken, "DELEGATED", List.of(employee));
        reviewDecision(founderToken, delegated, "APPROVE");
        dueAt(str(delegated, "id"), end, endMinute);
        // Approval is a visibility boundary: pending and rejected tasks must stay private.
        var pending = createTask(managerToken, "DELEGATED", List.of(peer));
        dueAt(str(pending, "id"), end, endMinute);
        var rejected = createTask(managerToken, "DELEGATED", List.of(peer));
        reviewDecision(founderToken, rejected, "REJECT");
        dueAt(str(rejected, "id"), end, endMinute);
        var personal = createTask(employeeToken, "PERSONAL", List.of());
        reviewDecision(leadToken, personal, "APPROVE");
        dueAt(str(personal, "id"), end, endMinute);
        request("POST", "/tasks/"+str(personal, "id")+"/complete", employeeToken,
                fields("expectedAssignmentVersion", 1), 200);
        acceptCompletion(str(personal, "id"), leadToken);
        assertTrue(notifications.scanDeadlines() >= 1);
        assertEquals(1, countKind(employeeToken, "DEADLINE"));
        assertEquals(0, unread(peerToken));
        assertNotNull(items(request("GET", "/notifications?limit=100", employeeToken, null, 200)).stream()
                .filter(n -> "DEADLINE".equals(n.get("kind"))).findFirst().get().get("dueAt"));
        // 已完成的任务不产生截止提醒（US29），重复扫描也不重复生成
        notifications.scanDeadlines();
        assertEquals(1, countKind(employeeToken, "DEADLINE"));
    }

    @Test
    void returningToEarlierProgressIsANewEventAndPersonalStatusIsNotDuplicated() throws Exception {
        var task = createTask(employeeToken, "PERSONAL", List.of());
        reviewDecision(leadToken, task, "APPROVE");
        String assignmentId = assignment(str(task, "id"), employee);
        int version = 1;
        for (int progress : List.of(50, 75, 50, 50)) {
            request("POST", "/task-assignments/"+assignmentId+"/progress-records", employeeToken,
                    fields("expectedVersion", version++, "progressPercent", progress), 201);
        }
        assertEquals(3, countKind(employeeToken, "STATUS"));
        assertEquals(0, countKind(peerToken, "STATUS"));
    }

    @Test
    void concurrentDuplicateNotificationsKeepOneRecordWithoutFailingCallers() throws Exception {
        var task = createTask(employeeToken, "PERSONAL", List.of());
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(8)) {
            var results = new ArrayList<Future<?>>();
            for (int i = 0; i < 8; i++) results.add(pool.submit(() -> {
                start.await();
                notifications.emit(enterprise, employee, "STATUS", str(task, "id"), null,
                        "Concurrent", "Same event", "concurrent-test", null);
                return null;
            }));
            start.countDown();
            for (var result : results) result.get(15, TimeUnit.SECONDS);
        }
        assertEquals(1, countKind(employeeToken, "STATUS"));
    }

    private void dueAt(String taskId, LocalDate end, int endMinute) {
        db.update("UPDATE task SET start_date=?,end_date=?,time_kind='TIMED',start_minute=0,end_minute=?"
                + " WHERE enterprise_id=? AND id=?", end, end, endMinute, enterprise, taskId);
    }

    private long unread(String token) throws Exception {
        return number(request("GET", "/notifications/unread-count", token, null, 200), "unreadCount");
    }

    private long countKind(String token, String kind) throws Exception {
        return items(request("GET", "/notifications?limit=100", token, null, 200)).stream()
                .filter(n -> kind.equals(n.get("kind")) && (kind.equals(n.get("eventType")) || n.get("eventType") == null))
                .count();
    }

    private Map<String, Object> user(String id) throws Exception {
        return items(request("GET", "/admin/users?limit=100", adminToken, null, 200)).stream().filter(value -> id.equals(value.get("id"))).findFirst().orElseThrow();
    }

    private Map<String, Object> handoff(String id) throws Exception {
        return items(request("GET", "/admin/credential-handoffs?userId=" + id, adminToken, null, 200)).getFirst();
    }

    @Test
    void initialCredentialHandoffSurvivesNewAdminSessionAndUsesCurrentLogin() throws Exception {
        var first = handoff(employee);
        assertEquals("AVAILABLE", first.get("status"));
        assertEquals(PASSWORD, first.get("initialPassword"));
        assertNotNull(first.get("expiresAt"));
        var encrypted = db.one("SELECT * FROM credential_handoff WHERE enterprise_id=? AND user_id=?", enterprise, employee);
        assertFalse(str(encrypted, "encrypted_password").contains(PASSWORD));
        assertNotEquals(encrypted.get("encrypted_password"), db.one("SELECT encrypted_password FROM credential_handoff WHERE enterprise_id=? AND user_id=?", enterprise, peer).get("encrypted_password"));
        var person = user(employee);
        assertFalse(person.containsKey("initialPassword"));
        assertFalse(person.containsKey("encryptedPassword"));
        db.update("UPDATE app_user SET login_name='renamed-employee' WHERE enterprise_id=? AND id=?", enterprise, employee);
        String newAdmin = login("admin");
        var again = items(request("GET", "/admin/credential-handoffs", newAdmin, null, 200));
        var found = again.stream().filter(value -> employee.equals(value.get("personId"))).findFirst().orElseThrow();
        assertEquals("renamed-employee", found.get("loginName"));
        assertEquals(PASSWORD, found.get("initialPassword"));
        assertTrue(again.stream().noneMatch(value -> admin.equals(value.get("personId"))));
        var response = mvc.perform(MockMvcRequestBuilders.get("/api/v1/admin/credential-handoffs").header("Authorization", "Bearer " + adminToken)).andReturn().getResponse();
        assertTrue(response.getHeader("Cache-Control").contains("no-store"));
    }

    @Test
    void employeeChangeErasesHandoffEvenWhenPasswordTextIsUnchanged() throws Exception {
        String second = session(employee);
        request("POST", "/me/password", employeeToken, fields("currentPassword", PASSWORD, "newPassword", PASSWORD), 204);
        assertEquals("CHANGED", handoff(employee).get("status"));
        assertFalse(handoff(employee).containsKey("initialPassword"));
        var stored = db.one("SELECT * FROM credential_handoff WHERE enterprise_id=? AND user_id=?", enterprise, employee);
        assertNull(stored.get("encrypted_password"));
        assertNull(stored.get("hash_fingerprint"));
        request("GET", "/me", employeeToken, null, 401);
        request("GET", "/me", second, null, 200);
        assertEquals(PASSWORD, handoff(peer).get("initialPassword"));
    }

    @Test
    void resetReplacesDeliverablePasswordAndExpiryErasesIt() throws Exception {
        request("POST", "/admin/users/" + employee + "/password-reset", adminToken,
                fields("expectedVersion", number(user(employee), "version"), "newPassword", "replacement-delivery-password"), 200);
        assertEquals("replacement-delivery-password", handoff(employee).get("initialPassword"));
        db.update("UPDATE credential_handoff SET expires_at=? WHERE enterprise_id=? AND user_id=?", OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(1), enterprise, employee);
        assertEquals("EXPIRED", handoff(employee).get("status"));
        assertFalse(handoff(employee).containsKey("initialPassword"));
        assertNull(db.one("SELECT encrypted_password FROM credential_handoff WHERE enterprise_id=? AND user_id=?", enterprise, employee).get("encrypted_password"));
    }

    @Test
    void handoffRejectsUnauthorizedForeignAdminAndTamperedCiphertext() throws Exception {
        request("GET", "/admin/credential-handoffs", null, null, 401);
        request("GET", "/admin/credential-handoffs", employeeToken, null, 403);
        request("GET", "/admin/credential-handoffs?userId=" + admin, adminToken, null, 403);
        request("GET", "/admin/credential-handoffs?userId=" + UUID.randomUUID(), adminToken, null, 404);
        var foreign = request("POST", "/admin/enterprise-initializations", null,
                fields("loginDomain", "handoff-foreign-" + UUID.randomUUID(), "name", "Foreign", "adminLoginName", "foreign-admin", "adminPassword", PASSWORD, "adminDisplayName", "Foreign"), 201,
                "X-Bootstrap-Token", "integration-tests-only-bootstrap");
        request("GET", "/admin/credential-handoffs?userId=" + foreign.get("adminUserId"), adminToken, null, 404);
        String cipher = str(db.one("SELECT encrypted_password FROM credential_handoff WHERE enterprise_id=? AND user_id=?", enterprise, peer), "encrypted_password");
        db.update("UPDATE credential_handoff SET encrypted_password=? WHERE enterprise_id=? AND user_id=?", cipher, enterprise, employee);
        assertEquals("HANDOFF_UNAVAILABLE", request("GET", "/admin/credential-handoffs?userId=" + employee, adminToken, null, 503).get("code"));
        assertEquals(PASSWORD, handoff(peer).get("initialPassword"));
    }

    @Test
    void legacyDisabledAndExternallyChangedAccountsNeverExportGuessedCredentials() throws Exception {
        db.update("DELETE FROM credential_handoff WHERE enterprise_id=? AND user_id=?", enterprise, employee);
        assertEquals("UNAVAILABLE", handoff(employee).get("status"));
        db.update("UPDATE app_user SET password_hash='external-update' WHERE enterprise_id=? AND id=?", enterprise, peer);
        assertEquals("CHANGED", handoff(peer).get("status"));
        assertFalse(handoff(peer).containsKey("initialPassword"));
        db.update("UPDATE app_user SET status='DISABLED' WHERE enterprise_id=? AND id=?", enterprise, lead);
        assertEquals("UNAVAILABLE", handoff(lead).get("status"));
        assertFalse(handoff(lead).containsKey("initialPassword"));
    }

    @Test
    void concurrentExportCannotRestoreSecretsAfterEmployeeChange() throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(1);
            var export = pool.submit(() -> { start.await(); return handoff(employee); });
            var change = pool.submit(() -> { start.await(); return request("POST", "/me/password", employeeToken, fields("currentPassword", PASSWORD, "newPassword", "self-selected-secret-123"), 204); });
            start.countDown(); export.get(20, TimeUnit.SECONDS); change.get(20, TimeUnit.SECONDS);
        }
        assertEquals("CHANGED", handoff(employee).get("status"));
        assertFalse(handoff(employee).containsKey("initialPassword"));
    }

    @Test
    void scheduledCleanupErasesExpiredAndExternallyChangedSecrets() throws Exception {
        db.update("UPDATE credential_handoff SET expires_at=? WHERE enterprise_id=? AND user_id=?", OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(1), enterprise, employee);
        db.update("UPDATE app_user SET password_hash='external-update' WHERE enterprise_id=? AND id=?", enterprise, peer);
        credentialHandoffs.expire();
        assertEquals("EXPIRED", handoff(employee).get("status"));
        assertEquals("CHANGED", handoff(peer).get("status"));
        assertNull(db.one("SELECT encrypted_password FROM credential_handoff WHERE enterprise_id=? AND user_id=?", enterprise, employee).get("encrypted_password"));
        assertNull(db.one("SELECT encrypted_password FROM credential_handoff WHERE enterprise_id=? AND user_id=?", enterprise, peer).get("encrypted_password"));
    }

    private Map<String,Object> revision(long version,String title) {
        var body=taskBody("PERSONAL",List.of(),List.of(),null);
        body.remove("kind"); body.remove("recipientIds");
        body.put("expectedVersion",version); body.put("title",title); body.put("description","Revised explanation");
        return body;
    }

    @Test void effectiveEditsRetainOldContentUntilApprovalAndRejectionPreservesIt() throws Exception {
        var task=createTask(employeeToken,"PERSONAL",List.of());
        String id=str(task,"id"); reviewDecision(leadToken,task,"APPROVE");
        var pending=request("PATCH","/tasks/"+id,employeeToken,revision(1,"Rejected revision"),200);
        assertEquals("Task",pending.get("title")); assertEquals("APPROVED",pending.get("reviewStatus"));
        String first=(String)pending.get("pendingEditReviewId"); assertNotNull(first);
        assertEquals(1,request("GET","/task-reviews/pending-count",leadToken,null,200).get("count"));
        var review=request("GET","/task-reviews/"+first,leadToken,null,200);
        assertEquals("EDIT",review.get("reviewKind")); assertEquals(List.of("APPROVE","REJECT"),review.get("allowedActions"));
        String relation=assignment(id,employee);
        request("POST","/task-assignments/"+relation+"/progress-records",employeeToken,fields("expectedVersion",1,"note","Old content remains executable"),201);
        request("POST","/task-reviews/"+first+"/decision",leadToken,fields("expectedVersion",0,"decision","REJECT"),200);
        var old=request("GET","/tasks/"+id,employeeToken,null,200);
        assertEquals("Task",old.get("title")); assertEquals("APPROVED",old.get("reviewStatus"));
        var next=request("PATCH","/tasks/"+id,employeeToken,revision(number(old,"version"),"Accepted revision"),200);
        String second=(String)next.get("pendingEditReviewId");
        var resubmitted = request("GET", "/task-reviews/" + second, leadToken, null, 200);
        assertEquals("Task", ((Map<?, ?>) resubmitted.get("previousSnapshot")).get("title"));
        request("POST","/task-reviews/"+second+"/decision",leadToken,fields("expectedVersion",0,"decision","APPROVE"),200);
        var changed=request("GET","/tasks/"+id,employeeToken,null,200);
        assertEquals("Accepted revision",changed.get("title")); assertEquals("Revised explanation",changed.get("description"));
        assertEquals(2,number(db.entity("task_assignment",enterprise,relation),"version"));
        assertEquals(0,request("GET","/task-reviews/pending-count",leadToken,null,200).get("count"));
    }

    @Test void supersededEffectiveEditsCannotApplyAndFounderEditsNeedNoReview() throws Exception {
        var task=createTask(employeeToken,"PERSONAL",List.of()); reviewDecision(leadToken,task,"APPROVE");
        String id=str(task,"id");
        var first=request("PATCH","/tasks/"+id,employeeToken,revision(1,"First proposal"),200);
        var second=request("PATCH","/tasks/"+id,employeeToken,revision(2,"Second proposal"),200);
        String old=(String)first.get("pendingEditReviewId");
        assertEquals(List.of(),request("GET","/task-reviews/"+old,leadToken,null,200).get("allowedActions"));
        request("POST","/task-reviews/"+old+"/decision",leadToken,fields("expectedVersion",0,"decision","APPROVE"),409);
        request("POST","/task-reviews/"+second.get("pendingEditReviewId")+"/decision",leadToken,fields("expectedVersion",0,"decision","APPROVE"),200);
        assertEquals("Second proposal",request("GET","/tasks/"+id,employeeToken,null,200).get("title"));
        var founderTask=createTask(founderToken,"DELEGATED",List.of(employee));
        var direct=request("PATCH","/tasks/"+founderTask.get("id"),founderToken,revision(0,"Founder edit"),200);
        assertEquals("Founder edit",direct.get("title")); assertNull(direct.get("pendingEditReviewId"));
        assertEquals(0,db.rows("SELECT id FROM task_review WHERE enterprise_id=? AND task_id=?",enterprise,founderTask.get("id")).size());
        request("PATCH","/tasks/"+founderTask.get("id"),employeeToken,revision(1,"Unauthorized"),404);
    }

    @Test void textProgressAndWorkStatusPreserveSuperiorAcceptance() throws Exception {
        var task=createTask(managerToken,"DELEGATED",List.of(employee,peer)); reviewDecision(founderToken,task,"APPROVE");
        String id=str(task,"id"), relation=assignment(id,employee), peerRelation=assignment(id,peer);
        Object description=task.get("description");
        var written=request("POST","/task-assignments/"+relation+"/progress-records",employeeToken,fields("expectedVersion",1,"note","Stage one completed"),201);
        assertEquals(0,((Number)((Map<?,?>)written.get("assignment")).get("progressPercent")).intValue());
        assertEquals(description,request("GET","/tasks/"+id,employeeToken,null,200).get("description"));
        request("PATCH","/task-assignments/"+relation+"/status",peerToken,fields("expectedVersion",2,"workStatus","COMPLETED"),404);
        request("PATCH","/task-assignments/"+relation+"/status",employeeToken,fields("expectedVersion",2,"workStatus","NOT_STARTED"),200);
        request("PATCH","/task-assignments/"+relation+"/status",employeeToken,fields("expectedVersion",2,"workStatus","IN_PROGRESS"),409);
        request("PATCH","/task-assignments/"+relation+"/status",employeeToken,fields("expectedVersion",3,"workStatus","IN_PROGRESS"),200);
        String key=UUID.randomUUID().toString();
        var completionBody=fields("expectedVersion",4,"workStatus","COMPLETED","note","Please inspect");
        var submitted=request("PATCH","/task-assignments/"+relation+"/status",employeeToken,completionBody,200,"Idempotency-Key",key);
        assertEquals(submitted,request("PATCH","/task-assignments/"+relation+"/status",employeeToken,completionBody,200,"Idempotency-Key",key));
        assertEquals(1,db.rows("SELECT id FROM task_completion_request WHERE enterprise_id=? AND assignment_id=?",enterprise,relation).size());
        assertEquals(2,db.rows("SELECT id FROM task_progress_record WHERE enterprise_id=? AND assignment_id=?",enterprise,relation).size());
        var submission=db.one("SELECT after_values FROM operation_log WHERE enterprise_id=? AND object_id=? AND action='SUBMIT'",enterprise,relation);
        assertTrue(str(submission,"after_values").contains("Please inspect"));
        assertEquals("AWAITING_ACCEPTANCE",((Map<?,?>)submitted.get("assignment")).get("executionStatus"));
        String completion=(String)((Map<?,?>)submitted.get("completionRequest")).get("id");
        request("POST","/task-completion-requests/"+completion+"/decision",employeeToken,fields("expectedVersion",0,"decision","ACCEPT"),404);
        request("POST","/task-completion-requests/"+completion+"/decision",managerToken,fields("expectedVersion",0,"decision","REJECT"),200);
        var again=request("PATCH","/task-assignments/"+relation+"/status",employeeToken,fields("expectedVersion",6,"workStatus","COMPLETED"),200);
        completion=(String)((Map<?,?>)again.get("completionRequest")).get("id");
        request("POST","/task-completion-requests/"+completion+"/decision",managerToken,fields("expectedVersion",0,"decision","ACCEPT"),200);
        assertEquals("COMPLETED",db.entity("task_assignment",enterprise,relation).get("work_status"));
        assertEquals("COMPLETED",db.entity("task_assignment",enterprise,peerRelation).get("execution_status"));
        request("PATCH","/task-assignments/"+relation+"/status",employeeToken,fields("expectedVersion",8,"workStatus","IN_PROGRESS"),409);
        request("POST","/task-assignments/"+peerRelation+"/progress-records",peerToken,fields("expectedVersion",1),409);
    }

    @Test void taskAndJournalAuditsCaptureCommittedSnapshotsAndSanitizedFailures() throws Exception {
        String key=UUID.randomUUID().toString();
        var tag=request("POST","/tags",founderToken,fields("name","Historical tag","colorHex","#123456"),201);
        String tagId=(String)tag.get("id");
        var body=taskBody("PERSONAL",List.of(),List.of(tagId),tagId);
        var task=request("POST","/tasks",employeeToken,body,201,"Idempotency-Key",key,"X-Client-Source","ANDROID");
        request("POST","/tasks",employeeToken,body,201,"Idempotency-Key",key,"X-Client-Source","ANDROID");
        var records=db.rows("SELECT * FROM operation_log WHERE enterprise_id=? AND object_id=? AND module='TASK'",enterprise,task.get("id"));
        assertEquals(1,records.size());assertEquals("ANDROID",records.getFirst().get("source"));
        assertEquals(0,number(records.getFirst(),"after_version"));
        assertTrue(str(records.getFirst(),"after_values").contains("Historical tag"));
        db.update("UPDATE enterprise_tag SET name='Current tag' WHERE enterprise_id=? AND id=?",enterprise,tagId);
        String logId=str(records.getFirst(),"id");
        db.update("UPDATE app_user SET display_name='Current renamed employee' WHERE enterprise_id=? AND id=?",enterprise,employee);
        var detail=request("GET","/admin/operation-logs/"+logId,adminToken,null,200);
        assertEquals("employee",((Map<?,?>)detail.get("actor")).get("displayName"));
        assertTrue(json.writeValueAsString(detail).contains("Historical tag"));
        assertFalse(json.writeValueAsString(detail).contains(str(db.entity("app_user", enterprise, employee), "id_number")));
        request("PATCH","/tasks/"+task.get("id"),peerToken,revision(0,"PRIVATE FAILED BODY"),404,"X-Client-Source","WEB");
        var failures=db.rows("SELECT * FROM operation_log WHERE enterprise_id=? AND object_id=? AND result='FAILURE'",enterprise,task.get("id"));
        assertEquals(1,failures.size());assertEquals("WEB",failures.getFirst().get("source"));
        assertNull(failures.getFirst().get("before_values")); assertNull(failures.getFirst().get("after_values"));
        var failure=request("GET","/admin/operation-logs/"+failures.getFirst().get("id"),adminToken,null,200);
        assertEquals(List.of(),failure.get("versions"));assertFalse(json.writeValueAsString(failure).contains("PRIVATE FAILED BODY"));
        var journal=journal(employeeToken,today,1);String journalId=str(journal,"id");
        request("PATCH","/work-logs/"+journalId,employeeToken,fields("expectedVersion",99),409,"X-Client-Source","ANDROID");
        assertEquals(0,number(db.entity("work_log",enterprise,journalId),"version"));
        assertEquals(1,db.rows("SELECT id FROM operation_log WHERE enterprise_id=? AND object_id=? AND result='SUCCESS'",enterprise,journalId).size());
        request("PATCH","/work-logs/"+journalId,employeeToken,fields("expectedVersion",0),200);
        request("DELETE","/work-logs/"+journalId,employeeToken,null,200);
        var deletion=db.one("SELECT * FROM operation_log WHERE enterprise_id=? AND object_id=? AND action='DELETE'",enterprise,journalId);
        assertNotNull(deletion.get("before_values"));assertNull(deletion.get("after_values"));
        request("GET","/admin/operation-logs/"+deletion.get("id"),employeeToken,null,403);
        assertEquals(0,db.rows("SELECT id FROM work_log WHERE enterprise_id=? AND id=?",enterprise,journalId).size());
    }

    @Test void effectiveEditAndApprovalRaceNeverAppliesSupersededContent() throws Exception {
        var task=createTask(employeeToken,"PERSONAL",List.of());reviewDecision(leadToken,task,"APPROVE");
        String id=str(task,"id");
        var first=request("PATCH","/tasks/"+id,employeeToken,revision(1,"First proposal"),200);
        var start=new CountDownLatch(1);
        try(var executor=Executors.newFixedThreadPool(2)) {
            var edit=executor.submit(()->{start.await();return raw("PATCH","/tasks/"+id,employeeToken,revision(2,"Second proposal"));});
            var approval=executor.submit(()->{start.await();return raw("POST","/task-reviews/"+first.get("pendingEditReviewId")+"/decision",leadToken,fields("expectedVersion",0,"decision","APPROVE"));});
            start.countDown();int edited=edit.get(20,TimeUnit.SECONDS).status(),decided=approval.get(20,TimeUnit.SECONDS).status();
            assertTrue((edited==200&&decided==409)||(edited==409&&decided==200),edited+"/"+decided);
            String title=str(db.entity("task",enterprise,id),"title");
            assertEquals(edited==200?"Task":"First proposal",title);
        }
    }

    @Test void failedJournalMutationRollsBackWritesButKeepsOnlySafeFailureAudit() throws Exception {
        var journal=journal(employeeToken,today,1);String id=str(journal,"id");
        String entry=(String)entries(journal).getFirst().get("entryId");
        Object content=db.entity("work_log_entry",enterprise,entry).get("content");
        request("PATCH","/work-logs/"+id,employeeToken,fields("expectedVersion",0,"upsertEntries",List.of(
                fields("entryId",entry,"content","Must roll back"),fields("entryId",UUID.randomUUID().toString(),"content","Private failure body"))),404,"X-Client-Source","ANDROID");
        assertEquals(content,db.entity("work_log_entry",enterprise,entry).get("content"));
        assertEquals(0,number(db.entity("work_log",enterprise,id),"version"));
        assertEquals(1,db.rows("SELECT id FROM operation_log WHERE enterprise_id=? AND object_id=? AND result='SUCCESS'",enterprise,id).size());
        var failure=db.one("SELECT * FROM operation_log WHERE enterprise_id=? AND object_id=? AND result='FAILURE'",enterprise,id);
        assertNull(failure.get("after_values"));assertFalse(str(failure,"failure_reason").contains("Private failure body"));
    }

    @Test void taskAuditFailureRollsBackTheTaskTransaction() throws Exception {
        String constraint="fixture_audit_"+UUID.randomUUID().toString().replace("-","");
        db.update("ALTER TABLE operation_log ADD CONSTRAINT "+constraint+" CHECK(enterprise_id<>'"+enterprise+"' OR module<>'TASK' OR result<>'SUCCESS')");
        try {
            request("POST","/tasks",employeeToken,taskBody("PERSONAL",List.of(),List.of(),null),409);
            assertEquals(0,db.rows("SELECT id FROM task WHERE enterprise_id=?",enterprise).size());
            assertEquals(0,db.rows("SELECT id FROM task_review WHERE enterprise_id=?",enterprise).size());
            assertEquals(0,db.rows("SELECT id FROM notification WHERE enterprise_id=?",enterprise).size());
            assertEquals(1,db.rows("SELECT id FROM operation_log WHERE enterprise_id=? AND module='TASK' AND result='FAILURE'",enterprise).size());
        } finally {db.update("ALTER TABLE operation_log DROP CONSTRAINT "+constraint);}
    }

    @Test void foreignTenantCannotUpdateStatusOrReadTaskAuditHistory() throws Exception {
        var task=createTask(employeeToken,"PERSONAL",List.of());reviewDecision(leadToken,task,"APPROVE");
        String relation=assignment(str(task,"id"),employee);
        var other=request("POST","/admin/enterprise-initializations",null,fields("loginDomain","foreign-"+UUID.randomUUID(),"name","Foreign","businessTimezone","Asia/Shanghai","adminLoginName","admin","adminPassword",PASSWORD,"adminDisplayName","Foreign admin"),201,"X-Bootstrap-Token","integration-tests-only-bootstrap");
        String foreign=(String)other.get("id");
        String foreignToken=(String)request("POST","/auth/login",null,fields("enterpriseDomain",other.get("loginDomain"),"loginName","admin","password",PASSWORD),200).get("accessToken");
        String logId=str(db.one("SELECT id FROM operation_log WHERE enterprise_id=? AND object_id=? AND action='CREATE'",enterprise,task.get("id")),"id");
        request("GET","/admin/operation-logs/"+logId,foreignToken,null,404);
        db.update("UPDATE user_role SET role_code='EMPLOYEE' WHERE enterprise_id=? AND user_id=?",foreign,other.get("adminUserId"));
        request("PATCH","/task-assignments/"+relation+"/status",foreignToken,fields("expectedVersion",1,"workStatus","COMPLETED"),404);
        assertEquals("ACTIVE",db.entity("task_assignment",enterprise,relation).get("execution_status"));
        var failure=db.one("SELECT * FROM operation_log WHERE enterprise_id=? AND object_id=? AND result='FAILURE'",foreign,relation);
        assertEquals("操作失败",failure.get("summary"));assertNull(failure.get("before_values"));
    }

    @Test void effectiveEditCannotBeApprovedAfterRecipientOrSupervisorContextChanges() throws Exception {
        var task=createTask(managerToken,"DELEGATED",List.of(employee)); reviewDecision(founderToken,task,"APPROVE");
        String id=str(task,"id");
        var proposal=request("PATCH","/tasks/"+id,managerToken,revision(1,"Should remain pending"),200);
        String review=(String)proposal.get("pendingEditReviewId");
        db.update("UPDATE app_user SET status='DISABLED' WHERE enterprise_id=? AND id=?",enterprise,employee);
        request("POST","/task-reviews/"+review+"/decision",founderToken,fields("expectedVersion",0,"decision","APPROVE"),409);
        db.update("UPDATE app_user SET status='ACTIVE' WHERE enterprise_id=? AND id=?",enterprise,employee);
        db.update("UPDATE app_user SET supervisor_user_id=? WHERE enterprise_id=? AND id=?",lead,enterprise,manager);
        request("POST","/task-reviews/"+review+"/decision",founderToken,fields("expectedVersion",0,"decision","APPROVE"),409);
        assertEquals("Task",db.entity("task",enterprise,id).get("title"));
        assertEquals("APPROVED",db.entity("task",enterprise,id).get("review_status"));
        assertEquals("PENDING",db.entity("task_review",enterprise,review).get("decision"));
    }

}
