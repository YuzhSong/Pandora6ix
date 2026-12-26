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
public class CustomerServiceController {
    private final IdentityService identity;
    private final CustomerServiceWorkspace workspace;
    public CustomerServiceController(IdentityService identity,CustomerServiceWorkspace workspace){this.identity=identity;this.workspace=workspace;}
    @GetMapping("/crm/customers/{id}/service-context")
    public Object context(@PathVariable String id){return workspace.context(identity.current(),id);}
    @GetMapping("/crm/customers/{id}/followups")
    public Object followups(@PathVariable String id,@RequestParam(required=false) String cursor,@RequestParam(defaultValue="20") int limit,@RequestParam(required=false) String keyword){return workspace.followups(identity.current(),id,cursor,limit,keyword);}
    @PostMapping("/crm/customers/{id}/followups")
    @ResponseStatus(HttpStatus.CREATED)
    public Object followup(@PathVariable String id,@Valid @RequestBody Contracts.CrmFollowupCreate command){return workspace.followup(identity.current(),id,command);}
    @GetMapping("/crm/customers/{id}/entitlements/{entitlementId}/uses")
    public Object uses(@PathVariable String id,@PathVariable String entitlementId,@RequestParam(required=false) String cursor,@RequestParam(defaultValue="20") int limit){return workspace.uses(identity.current(),id,entitlementId,cursor,limit);}
    @PostMapping("/crm/customers/{id}/entitlements/{entitlementId}/uses")
    @ResponseStatus(HttpStatus.CREATED)
    public Object use(@PathVariable String id,@PathVariable String entitlementId,@Valid @RequestBody Contracts.CrmServiceUseCreate command){return workspace.use(identity.current(),id,entitlementId,command);}
    @GetMapping("/crm/customers/{id}/timeline")
    public Object timeline(@PathVariable String id,@RequestParam(required=false) String type,@RequestParam(required=false) String cursor,@RequestParam(defaultValue="20") int limit){return workspace.timeline(identity.current(),id,type,cursor,limit);}
    @GetMapping("/crm/customers/{id}/service-records/{type}/{recordId}")
    public Object detail(@PathVariable String id,@PathVariable String type,@PathVariable String recordId){return workspace.detail(identity.current(),id,type,recordId);}
}
