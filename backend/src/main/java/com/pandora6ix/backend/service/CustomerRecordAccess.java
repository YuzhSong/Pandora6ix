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

    /** All active contact user ids for a customer: the mirror owner plus association rows. */
    Set<String> activeContactIds(Map<String,Object> row) {
        Set<String> ids = new HashSet<>();
        if (CustomerContactExpiry.active(row)) ids.add(str(row,"owner_user_id"));
        for (var contact : db.rows("SELECT user_id FROM crm_customer_contact WHERE enterprise_id=? AND customer_id=? AND expires_at>CURRENT_TIMESTAMP",
                str(row,"enterprise_id"), str(row,"id"))) ids.add(str(contact,"user_id"));
        return ids;
    }

    /** True when the actor personally is an active contact of this customer (not merely a manager). */
    boolean isActiveContact(IdentityService.Actor actor, Map<String,Object> row) {
        return activeContactIds(row).contains(actor.id());
    }

    /** Union of field grants across every active contact row, for read visibility of shared records. */
    Set<String> activeGrants(Map<String,Object> row) {
        Set<String> grants = new HashSet<>();
        String mirror = str(row,"granted_fields");
        if (CustomerContactExpiry.active(row) && mirror != null)
            grants.addAll(Arrays.asList(mirror.split(",")));
        for (var contact : db.rows("SELECT granted_fields FROM crm_customer_contact WHERE enterprise_id=? AND customer_id=? AND expires_at>CURRENT_TIMESTAMP",
                str(row,"enterprise_id"), str(row,"id"))) {
            String value = str(contact,"granted_fields");
            if (value != null && !value.isBlank()) grants.addAll(Arrays.asList(value.split(",")));
        }
        grants.remove("");
        return grants;
    }

    public Map<String,Object> customer(IdentityService.Actor actor, String id, boolean lock) {
        if (!full(actor)) actor.business();
        CustomerContactExpiry.clear(db,actor.enterpriseId());
        var row = lock ? db.lock("crm_customer",actor.enterpriseId(),id) : db.entity("crm_customer",actor.enterpriseId(),id);
        if (!full(actor)) {
            boolean readableByContact = isActiveContact(actor,row);
            boolean readableByHierarchy = scope.readable(actor,str(row,"owner_user_id"));
            if (!readableByContact && !readableByHierarchy) throw BusinessException.missing();
            // Managers gain read access only, never authority to record services for another contact.
            if (lock && !readableByContact) throw BusinessException.forbidden();
        }
        return row;
    }
    public boolean allowed(IdentityService.Actor actor, Map<String,Object> row, String grant) {
        if (full(actor)) return true;
        if (isActiveContact(actor,row)) {
            // The actor sees exactly what their own contact row grants.
            return ownGrants(actor,row).contains(grant);
        }
        return activeGrants(row).contains(grant);
    }
    /** Effective field grants visible to this actor for a customer row (null means unrestricted). */
    public Set<String> visibleGrants(IdentityService.Actor actor, Map<String,Object> row) {
        if (full(actor)) return null;
        if (isActiveContact(actor,row)) return ownGrants(actor,row);
        Set<String> grants = new HashSet<>();
        String mirror = str(row,"granted_fields");
        if (mirror != null) grants.addAll(Arrays.asList(mirror.split(",")));
        grants.remove("");
        return grants;
    }
    private Set<String> ownGrants(IdentityService.Actor actor, Map<String,Object> row) {
        Set<String> grants = new HashSet<>();
        if (actor.id().equals(str(row,"owner_user_id")) && CustomerContactExpiry.active(row)) {
            String mirror = str(row,"granted_fields");
            if (mirror != null) grants.addAll(Arrays.asList(mirror.split(",")));
        }
        for (var contact : db.rows("SELECT user_id,granted_fields FROM crm_customer_contact WHERE enterprise_id=? AND customer_id=? AND user_id=? AND expires_at>CURRENT_TIMESTAMP",
                str(row,"enterprise_id"), str(row,"id"), actor.id())) {
            String value = str(contact,"granted_fields");
            if (value != null && !value.isBlank()) grants.addAll(Arrays.asList(value.split(",")));
        }
        grants.remove("");
        return grants;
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
