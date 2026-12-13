package com.pandora6ix.backend.service;
import com.pandora6ix.backend.api.BusinessException;
import com.pandora6ix.backend.repository.BusinessDb;
import org.springframework.stereotype.Service;
import java.util.*;
import static com.pandora6ix.backend.repository.BusinessDb.*;

@Service
public class CustomerRecordAccess {
    private final BusinessDb db;
    private final ScopeService scope;
    public CustomerRecordAccess(BusinessDb db, ScopeService scope) { this.db = db; this.scope = scope; }
    // Preserve the dedicated system administration console; an extra ADMIN role on an
    // employee must not bypass the business customer's field grants or hierarchy.
    public static boolean full(IdentityService.Actor actor) { return actor.has("FOUNDER") || actor.has("ADMIN") && actor.businessRank()==99; }
    public Map<String,Object> customer(IdentityService.Actor actor, String id, boolean lock) {
        if (!full(actor)) actor.business();
        CustomerContactExpiry.clear(db,actor.enterpriseId());
        var row = lock ? db.lock("crm_customer",actor.enterpriseId(),id) : db.entity("crm_customer",actor.enterpriseId(),id);
        if (!full(actor) && (!CustomerContactExpiry.active(row) || !scope.readable(actor,str(row,"owner_user_id")))) throw BusinessException.missing();
        // Managers gain read access only, never authority to record services for another owner.
        if (lock && !full(actor) && !actor.id().equals(str(row,"owner_user_id"))) throw BusinessException.forbidden();
        return row;
    }
    public boolean allowed(IdentityService.Actor actor, Map<String,Object> row, String grant) {
        return full(actor) || Arrays.asList(Optional.ofNullable(str(row,"granted_fields")).orElse("").split(",")).contains(grant);
    }
    public Map<String,Object> require(IdentityService.Actor actor, String id, String collection, boolean lock) {
        var row = customer(actor,id,lock);
        if (!allowed(actor,row,"records:"+collection)) throw BusinessException.forbidden();
        return row;
    }
    public void requireExecutor(IdentityService.Actor actor) {
        if (full(actor)) throw BusinessException.forbidden();
        actor.business();
    }
    public Map<String,Object> executor(IdentityService.Actor actor, String requested) {
        String target = requested == null || requested.isBlank() ? actor.id() : requested;
        if (!full(actor) && !target.equals(actor.id())) throw BusinessException.forbidden();
        return db.one("SELECT id,display_name FROM app_user WHERE enterprise_id=? AND id=? AND status='ACTIVE' AND employment_status='IN_SERVICE'",actor.enterpriseId(),target);
    }
}
