package com.pandora6ix.backend.service;

import com.pandora6ix.backend.api.Contracts;
import java.lang.reflect.InvocationTargetException;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CustomerMembershipTests {
    private Contracts.CrmProfileDetails normalize(String phone, String email, Boolean member, String expiry) throws Exception {
        var method = CrmCustomerService.class.getDeclaredMethod("normalizeDetails", Contracts.CrmProfileDetails.class);
        method.setAccessible(true);
        return (Contracts.CrmProfileDetails) method.invoke(null,
                new Contracts.CrmProfileDetails(null, phone, email, null, null, null, expiry, null, member));
    }

    @Test void phoneIsRequiredAndStrictlyElevenAsciiDigits() throws Exception {
        for (String phone : List.of("", " ", "1234567890", "123456789012", "+8613800000000", "1380000000a", "１３８００００００００"))
            assertThrows(InvocationTargetException.class, () -> normalize(phone, null, false, null));
        assertEquals("13800000000", normalize(" 13800000000 ", null, false, null).phone());
    }

    @Test void emailIsOptionalButMalformedValuesAreRejected() throws Exception {
        assertNull(normalize("13800000000", " ", false, null).email());
        assertEquals("a@example.test", normalize("13800000000", "a@example.test", false, null).email());
        for (String email : List.of("abc", "a@", "@b.test", "a@@b.test", "a b@c.test"))
            assertThrows(InvocationTargetException.class, () -> normalize("13800000000", email, false, null));
    }

    @Test void nonMemberExpiryIsDiscardedAndMemberDateDoesNotChangeIdentity() throws Exception {
        assertNull(normalize("13800000000", null, false, "2028-02-29").membershipExpiresOn());
        assertNull(normalize("13800000000", null, false, "invalid").membershipExpiresOn());
        assertEquals("2028-02-29", normalize("13800000000", null, true, "2028-02-29").membershipExpiresOn());
        assertTrue(normalize("13800000000", null, true, null).isMember());
        assertTrue(normalize("13800000000", null, true, "2020-01-01").isMember());
        assertThrows(InvocationTargetException.class, () -> normalize("13800000000", null, true, "2027-02-29"));
    }

    @Test void historicalGrantsCollapseWithoutAddingContactAccess() {
        assertEquals(List.of("isMember"), CustomerFieldGrants.validate(List.of("membershipTier", "membershipStatus", "isMember")));
    }
}
