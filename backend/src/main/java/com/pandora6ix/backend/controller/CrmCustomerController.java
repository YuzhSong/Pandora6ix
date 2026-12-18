package com.pandora6ix.backend.controller;

import com.pandora6ix.backend.api.Contracts;
import com.pandora6ix.backend.service.CrmCustomerRecordsService;
import com.pandora6ix.backend.service.CrmCustomerService;
import com.pandora6ix.backend.service.IdentityService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!dev2")
@RequestMapping("/api/v1")
public class CrmCustomerController {
    private final IdentityService identity;
    private final CrmCustomerService customers;
    private final CrmCustomerRecordsService records;

    public CrmCustomerController(IdentityService identity, CrmCustomerService customers, CrmCustomerRecordsService records) {
        this.identity = identity;
        this.customers = customers;
        this.records = records;
    }

    @PostMapping("/admin/crm/customer-imports")
    @ResponseStatus(HttpStatus.CREATED)
    public Object importCustomers(@Valid @RequestBody Contracts.CustomerImport command) {
        return customers.importCustomers(identity.current(), command);
    }

    @PostMapping("/admin/crm/customer-imports/check")
    public Object checkImport(@Valid @RequestBody Contracts.CustomerImport command){return customers.duplicates(identity.current(),command);}

    @GetMapping("/crm/customers")
    public Object list(@RequestParam(required = false) String cursor, @RequestParam(defaultValue = "20") int limit,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) String departmentId,
            @RequestParam(required = false) String orgUnitId,
            @RequestParam(required = false) String customerType, @RequestParam(required = false) String source,
            @RequestParam(required = false) String membershipTier, @RequestParam(required = false) String membershipExpiry,
            @RequestParam(required = false) String assignment, @RequestParam(required=false) String ownership) {
        return customers.list(identity.current(), cursor, limit, keyword, departmentId, orgUnitId,
                customerType, source, membershipTier, membershipExpiry, assignment, ownership);
    }

    @GetMapping("/crm/customer-capabilities")
    public Object capabilities() { return customers.capabilities(identity.current()); }

    @GetMapping("/crm/customers/{id}")
    public Object detail(@PathVariable String id) {
        return customers.detail(identity.current(), id);
    }

    @PostMapping("/crm/customers")
    @ResponseStatus(HttpStatus.CREATED)
    public Object create(@Valid @RequestBody Contracts.CrmCustomerCreate command) {
        return customers.create(identity.current(), command);
    }

    @PatchMapping("/crm/customers/{id}")
    public Object edit(@PathVariable String id, @Valid @RequestBody Contracts.CrmCustomerEdit command) {
        return customers.edit(identity.current(), id, command);
    }

    @PatchMapping("/crm/customers/{id}/department")
    public Object changeDepartment(@PathVariable String id, @Valid @RequestBody Contracts.CrmCustomerDepartment command) {
        return customers.changeDepartment(identity.current(), id, command);
    }

    @PatchMapping("/crm/customers/{id}/owner")
    public Object changeOwner(@PathVariable String id, @Valid @RequestBody Contracts.CrmCustomerOwner command) {
        return customers.changeOwner(identity.current(), id, command);
    }

    @GetMapping("/crm/customers/{id}/contacts")
    public Object contacts(@PathVariable String id) {
        return customers.contacts(identity.current(), id);
    }

    @PatchMapping("/crm/customers/{id}/contacts")
    public Object changeContacts(@PathVariable String id, @Valid @RequestBody Contracts.CrmCustomerContactsCommand command) {
        return customers.changeContacts(identity.current(), id, command);
    }

    @GetMapping("/crm/customers/{id}/activities")
    public Object activities(@PathVariable String id, @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int limit) {
        return records.activities(identity.current(), id, cursor, limit);
    }

    @PostMapping("/crm/customers/{id}/activities")
    @ResponseStatus(HttpStatus.CREATED)
    public Object createActivity(@PathVariable String id, @Valid @RequestBody Contracts.CrmActivityCreate command) {
        return records.createActivity(identity.current(), id, command);
    }

    @GetMapping("/crm/customers/{id}/entitlements")
    public Object entitlements(@PathVariable String id, @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int limit) {
        return records.entitlements(identity.current(), id, cursor, limit);
    }

    @PostMapping("/crm/customers/{id}/entitlements")
    @ResponseStatus(HttpStatus.CREATED)
    public Object createEntitlement(@PathVariable String id, @Valid @RequestBody Contracts.CrmEntitlementCreate command) {
        return records.createEntitlement(identity.current(), id, command);
    }

    @PatchMapping("/crm/customers/{id}/entitlements/{entitlementId}/status")
    public Object changeEntitlementStatus(@PathVariable String id, @PathVariable String entitlementId,
            @Valid @RequestBody Contracts.CrmEntitlementStatus command) {
        return records.changeEntitlementStatus(identity.current(), id, entitlementId, command);
    }
}
