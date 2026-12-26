package com.pandora6ix.backend.controller;

import com.pandora6ix.backend.api.Contracts;
import com.pandora6ix.backend.service.IdentityService;
import com.pandora6ix.backend.service.PersonalDailyItemService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class PersonalDailyItemController {
    private final IdentityService identity;
    private final PersonalDailyItemService items;

    public PersonalDailyItemController(IdentityService identity, PersonalDailyItemService items) {
        this.identity = identity;
        this.items = items;
    }

    @GetMapping("/personal-daily-items")
    public Object list(@RequestParam(required = false) String cursor, @RequestParam(defaultValue = "100") int limit) {
        return items.list(identity.current(), cursor, limit);
    }

    @GetMapping("/personal-daily-items/{id}")
    public Object get(@PathVariable String id) {
        return items.get(identity.current(), id);
    }

    @PostMapping("/personal-daily-items")
    @ResponseStatus(HttpStatus.CREATED)
    public Object create(@Valid @RequestBody Contracts.PersonalDailyItemInput input) {
        return items.create(identity.current(), input);
    }

    @PutMapping("/personal-daily-items/{id}")
    public Object update(@PathVariable String id, @Valid @RequestBody Contracts.PersonalDailyItemInput input) {
        return items.update(identity.current(), id, input);
    }

    @DeleteMapping("/personal-daily-items/{id}")
    public Object delete(@PathVariable String id) {
        return items.delete(identity.current(), id);
    }
}
