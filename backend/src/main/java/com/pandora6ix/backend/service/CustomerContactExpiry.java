package com.pandora6ix.backend.service;

import com.pandora6ix.backend.repository.BusinessDb;
import java.time.OffsetDateTime;
import java.util.Map;
import static com.pandora6ix.backend.repository.BusinessDb.str;

/** Conditional cleanup cannot revoke a concurrently renewed allocation. Reads also check the instant. */
final class CustomerContactExpiry {
    private CustomerContactExpiry() {}
    static void clear(BusinessDb db, String enterprise) {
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
