package com.pandora6ix.backend.controller;

import com.pandora6ix.backend.api.Contracts;
import com.pandora6ix.backend.service.CrmMallOrders;
import com.pandora6ix.backend.service.IdentityService;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!dev2")
@RequestMapping("/api/v1")
public class CrmMallOrderController {
    private final IdentityService identity;
    private final CrmMallOrders orders;

    public CrmMallOrderController(IdentityService identity, CrmMallOrders orders) {
        this.identity = identity;
        this.orders = orders;
    }

    @PostMapping("/admin/crm/mall-orders/preview")
    public Object preview(@Valid @RequestBody Contracts.CrmMallOrderBatch command) {
        return orders.preview(identity.current(), command);
    }

    @PostMapping("/admin/crm/mall-orders/import")
    public Object submit(@Valid @RequestBody Contracts.CrmMallOrderBatch command) {
        return orders.submit(identity.current(), command);
    }

    @GetMapping("/admin/crm/mall-orders")
    public Object orders(@RequestParam(required = false) String customerId, @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String cursor, @RequestParam(defaultValue = "10") int limit) {
        return orders.list(identity.current(), customerId, keyword, cursor, limit);
    }

    @GetMapping("/admin/crm/customers/{id}/mall-membership")
    public Object membership(@PathVariable String id) {
        return orders.membership(identity.current(), id);
    }

    @PutMapping("/admin/crm/customers/{id}/mall-user")
    public Object link(@PathVariable String id, @Valid @RequestBody Contracts.CrmMallUserLink command) {
        return orders.link(identity.current(), id, command.mallUserId());
    }

    @PostMapping("/admin/crm/customers/{id}/mall-membership")
    public Object addPeriod(@PathVariable String id, @Valid @RequestBody Contracts.CrmMallPeriodCreate command) {
        return orders.addPeriod(identity.current(), id, command.startsOn());
    }
}
