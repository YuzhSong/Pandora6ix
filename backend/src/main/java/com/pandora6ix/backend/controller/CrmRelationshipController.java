package com.pandora6ix.backend.controller;

import com.pandora6ix.backend.service.CrmRelationshipService;
import com.pandora6ix.backend.api.Contracts;
import com.pandora6ix.backend.service.IdentityService;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@Profile("!dev2")
@RequestMapping("/api/v1")
public class CrmRelationshipController {
    private final CrmRelationshipService relationships;
    private final IdentityService identities;

    public CrmRelationshipController(CrmRelationshipService relationships, IdentityService identities) {
        this.relationships = relationships;
        this.identities = identities;
    }

    @GetMapping("/admin/crm/internal-events")
    public Object events(@RequestParam(defaultValue = "") String keyword,
                         @RequestParam(required = false) LocalDate from,
                         @RequestParam(required = false) LocalDate to,
                         @RequestParam(required = false) String cursor,
                         @RequestParam(defaultValue = "20") int limit) {
        return relationships.events(identities.current(), keyword, from, to, cursor, limit);
    }

    @PostMapping("/admin/crm/internal-events")
    @ResponseStatus(HttpStatus.CREATED)
    public Object createEvent(@Valid @RequestBody Contracts.CrmInternalEventCreate input) {
        return relationships.createEvent(identities.current(), input);
    }

    @GetMapping("/admin/crm/member-awards")
    public Object awards(@RequestParam(defaultValue = "") String keyword,
                         @RequestParam(defaultValue = "") String month,
                         @RequestParam(defaultValue = "") String kind,
                         @RequestParam(defaultValue = "") String customerId,
                         @RequestParam(required = false) String cursor,
                         @RequestParam(defaultValue = "20") int limit) {
        return relationships.awards(identities.current(), keyword, month, kind, customerId, cursor, limit);
    }

    @PostMapping("/admin/crm/member-awards")
    @ResponseStatus(HttpStatus.CREATED)
    public Object createAward(@Valid @RequestBody Contracts.CrmMemberAwardCreate input) {
        return relationships.createAward(identities.current(), input);
    }
}
