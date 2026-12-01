package com.pandora6ix.backend.controller;

import com.pandora6ix.backend.api.Contracts;
import com.pandora6ix.backend.service.CrmCustomerService;
import com.pandora6ix.backend.service.IdentityService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class CrmCustomerController {
    private final IdentityService identity;
    private final CrmCustomerService customers;

    public CrmCustomerController(IdentityService identity, CrmCustomerService customers) {
        this.identity = identity;
        this.customers = customers;
    }

    @PostMapping("/admin/crm/customer-imports")
    @ResponseStatus(HttpStatus.CREATED)
    public Object importCustomers(@Valid @RequestBody Contracts.CustomerImport command) {
        return customers.importCustomers(identity.current(), command);
    }

    @GetMapping("/crm/customers")
    public Object list(@RequestParam(required = false) String cursor, @RequestParam(defaultValue = "20") int limit) {
        return customers.list(identity.current(), cursor, limit);
    }

    @GetMapping("/crm/customers/{id}")
    public Object detail(@PathVariable String id) {
        return customers.detail(identity.current(), id);
    }
}
