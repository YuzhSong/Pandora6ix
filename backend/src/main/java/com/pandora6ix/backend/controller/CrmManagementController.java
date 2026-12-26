package com.pandora6ix.backend.controller;
import com.pandora6ix.backend.api.Contracts;
import com.pandora6ix.backend.service.*;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
@RestController
@Profile("!dev2")
@RequestMapping("/api/v1")
public class CrmManagementController {
 private final IdentityService identity;private final CrmManagementWorkflow workflow;private final CrmManagementRecords records;
 public CrmManagementController(IdentityService identity,CrmManagementWorkflow workflow,CrmManagementRecords records){this.identity=identity;this.workflow=workflow;this.records=records;}
 @GetMapping("/admin/crm/customer-timeline")
 public Object timeline(@RequestParam String month,@RequestParam(required=false)String type,@RequestParam(required=false)String keyword,@RequestParam(required=false)String executorUserId,@RequestParam(required=false)String cursor,@RequestParam(defaultValue="20")int limit){return records.timeline(identity.current(),month,type,keyword,executorUserId,cursor,limit);}
 @GetMapping("/admin/crm/records")
 public Object records(@RequestParam(required=false)String type,@RequestParam(required=false)String customerId,@RequestParam(required=false)String executorUserId,@RequestParam(required=false)String keyword,@RequestParam(required=false)String from,@RequestParam(required=false)String to,@RequestParam(required=false)String status,@RequestParam(required=false)String cursor,@RequestParam(defaultValue="20")int limit){return records.list(identity.current(),type,customerId,executorUserId,keyword,from,to,status,cursor,limit);}
 @GetMapping("/crm/customers/{id}/contact-plans")
 public Object plans(@PathVariable String id,@RequestParam(required=false)String cursor,@RequestParam(defaultValue="20")int limit){return workflow.plans(identity.current(),id,cursor,limit);}
 @GetMapping("/crm/my-contact-plans")
 public Object myPlans(@RequestParam(required=false)String cursor,@RequestParam(defaultValue="20")int limit){return workflow.myPlans(identity.current(),cursor,limit);}
 @PostMapping("/crm/customers/{id}/contact-plans") @ResponseStatus(HttpStatus.CREATED)
 public Object create(@PathVariable String id,@Valid @RequestBody Contracts.CrmContactPlanCreate command){return workflow.createPlan(identity.current(),id,command);}
 @PatchMapping("/crm/customers/{id}/contact-plans/{planId}")
 public Object edit(@PathVariable String id,@PathVariable String planId,@Valid @RequestBody Contracts.CrmContactPlanEdit command){return workflow.editPlan(identity.current(),id,planId,command);}
 @PostMapping("/crm/customers/{id}/contact-plans/{planId}/cancel")
 public Object cancel(@PathVariable String id,@PathVariable String planId,@Valid @RequestBody Contracts.CrmContactPlanCancel command){return workflow.cancelPlan(identity.current(),id,planId,command);}
 @PatchMapping("/crm/customers/{id}/entitlements/{entitlementId}/enabled")
 public Object enabled(@PathVariable String id,@PathVariable String entitlementId,@Valid @RequestBody Contracts.CrmEntitlementEnabled command){return workflow.enableEntitlement(identity.current(),id,entitlementId,command);}
}
