package com.pandora6ix.backend.service;

import com.pandora6ix.backend.repository.BusinessDb;
import java.time.OffsetDateTime;
import java.util.Map;
import static com.pandora6ix.backend.repository.BusinessDb.str;

/** Conditional cleanup cannot revoke a concurrently renewed allocation. Reads also check the instant. */
final class CustomerContactExpiry {
    private CustomerContactExpiry() {}
    static void clear(BusinessDb db, String enterprise) {
        // Clean association rows whose mirrored owner has expired BEFORE the mirror is nulled,
        // so legacy /owner callers that simulate expiry by editing crm_customer stay consistent.
        db.update("""
            DELETE FROM crm_customer_contact cc WHERE cc.enterprise_id=? AND EXISTS (
                SELECT 1 FROM crm_customer c WHERE c.enterprise_id=cc.enterprise_id AND c.id=cc.customer_id
                    AND c.owner_user_id=cc.user_id
                    AND (c.owner_expires_at IS NULL OR c.owner_expires_at<=CURRENT_TIMESTAMP)
            )
            """, enterprise);
        db.update("""
            DELETE FROM crm_customer_contact WHERE enterprise_id=? AND expires_at<=CURRENT_TIMESTAMP
            """, enterprise);
        db.update("""
            UPDATE crm_customer SET owner_user_id=NULL,owner_expires_at=NULL,granted_fields=NULL,
                service_instruction=NULL,version=version+1
            WHERE enterprise_id=? AND owner_user_id IS NOT NULL
                AND (owner_expires_at IS NULL OR owner_expires_at<=CURRENT_TIMESTAMP)
            """, enterprise);
    }
    static boolean active(Map<String,Object> row) {
        Object expires = row.get("owner_expires_at");
        return str(row,"owner_user_id") != null && expires instanceof OffsetDateTime time
                && time.isAfter(OffsetDateTime.now());
    }
}
