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

    record Contact(String userId, String name, String grantedFields, String instruction, String expiresAt) {
        Set<String> grants() {
            var result = new HashSet<>(Arrays.asList(Optional.ofNullable(grantedFields).orElse("").split(",")));
            result.removeIf(field -> !CustomerFieldGrants.supported(field));
            if (result.removeAll(Set.of("membershipTier", "membershipStatus"))) result.add("isMember");
            return result;
        }
    }

    private Map<String,Contact> activeContacts(Map<String,Object> row) {
        var contacts = new LinkedHashMap<String,Contact>();
        if (CustomerContactExpiry.active(row)) {
            String id = str(row,"owner_user_id");
            contacts.put(id,new Contact(id,str(row,"owner_name"),str(row,"granted_fields"),
                    str(row,"service_instruction"),str(row,"owner_expires_at")));
        }
        for (var contact : db.rows("""
                SELECT c.user_id,u.display_name,c.granted_fields,c.service_instruction,c.expires_at
                FROM crm_customer_contact c JOIN app_user u ON u.enterprise_id=c.enterprise_id AND u.id=c.user_id
                WHERE c.enterprise_id=? AND c.customer_id=? AND c.expires_at>CURRENT_TIMESTAMP
                ORDER BY c.expires_at,c.user_id
                """,str(row,"enterprise_id"),str(row,"id"))) {
            String id = str(contact,"user_id");
            contacts.put(id,new Contact(id,str(contact,"display_name"),str(contact,"granted_fields"),
                    str(contact,"service_instruction"),str(contact,"expires_at")));
        }
        return contacts;
    }

    List<Contact> readableContacts(IdentityService.Actor actor, Map<String,Object> row) {
        var contacts = activeContacts(row);
        if (full(actor)) return List.copyOf(contacts.values());
        var own = contacts.get(actor.id());
        if (own != null) return List.of(own);
        if (actor.businessRank() >= 3) return List.of();
        var managed = scope.managed(actor);
        return contacts.values().stream().filter(contact -> managed.contains(contact.userId())).toList();
    }

    public Map<String,Object> customer(IdentityService.Actor actor, String id, boolean lock) {
        if (!full(actor)) actor.business();
        CustomerContactExpiry.clear(db,actor.enterpriseId());
        var row = lock ? db.lock("crm_customer",actor.enterpriseId(),id) : db.entity("crm_customer",actor.enterpriseId(),id);
        if (!full(actor)) {
            var contacts = readableContacts(actor,row);
            if (contacts.isEmpty()) throw BusinessException.missing();
            if (lock && contacts.stream().noneMatch(contact -> contact.userId().equals(actor.id()))) throw BusinessException.forbidden();
        }
        return row;
    }
    public boolean allowed(IdentityService.Actor actor, Map<String,Object> row, String grant) {
        return full(actor) || readableContacts(actor,row).stream().anyMatch(contact -> contact.grants().contains(grant));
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
