package com.pandora6ix.app.ui.crm

import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.*
import org.junit.Test

class CustomerMembershipTest {
    @Test fun phoneIsRequiredAndEmailIsOptional() {
        listOf("", " ", "1234567890", "123456789012", "+8613800000000", "1380000000a", "１３８００００００００").forEach {
            assertNotNull(customerContactError("phone", it))
        }
        assertNull(customerContactError("phone", "13800000000"))
        assertNull(customerContactError("email", ""))
        assertNull(customerContactError("email", "a@example.com"))
        listOf("abc", "a@", "@b.test", "a@@b.test").forEach { assertNotNull(customerContactError("email", it)) }
    }

    @Test fun nonMemberPayloadOmitsExpiryAndRetiredFields() {
        val values=mapOf("phone" to "13800000000", "isMember" to "false", "membershipExpiresOn" to "2028-02-29", "membershipNumber" to "OLD", "membershipTier" to "Gold", "membershipStatus" to "ACTIVE")
        val details=customerMembershipDetails(values)
        assertEquals("false", details["isMember"]!!.jsonPrimitive.content)
        assertFalse(details.containsKey("membershipExpiresOn"))
        assertFalse(details.containsKey("membershipNumber"))
        assertFalse(details.containsKey("membershipTier"))
        assertFalse(details.containsKey("membershipStatus"))
        assertEquals("2028-02-29", customerMembershipDetails(values+("isMember" to "true"))["membershipExpiresOn"]!!.jsonPrimitive.content)
    }

    @Test fun mallOrderFieldsAreExactlyThirteenAndIncludePhone() {
        assertEquals(13, mallInputFields.size)
        assertTrue("手机号" in mallInputFields)
        assertEquals(2, membershipExtraFields.size)
        assertTrue("会员备注" in membershipExtraFields)
    }

    @Test fun followupRequiresNextContactAfterOccurrence() {
        val occurred="2099-01-01T09:00:00Z"
        assertNull(followupValidationError(occurred, ""))
        assertNull(followupValidationError(occurred, "2099-01-02T09:00:00Z"))
        assertNotNull(followupValidationError(occurred, "2099-01-01T09:00:00Z"))
        assertNotNull(followupValidationError(occurred, "2098-12-31T09:00:00Z"))
        assertNotNull(followupValidationError("bad-time", ""))
    }

    @Test fun recordInstantUsesBusinessTimezone() {
        // 09:00 北京 = 01:00 UTC
        assertEquals("2099-01-01T01:00:00Z".take(16), recordInstant(java.time.LocalDate.of(2099,1,1),"09:00","Asia/Shanghai").take(16))
        assertTrue(recordInstant(java.time.LocalDate.of(2099,1,1),"",null).isNotBlank())
    }

    @Test fun recordedDateTimesShowBeijingSeconds() {
        assertEquals("2026-12-18 21:38:17", beijingDateTimeLabel("2026-12-18T13:38:17.482405Z"))
        assertEquals("2026-12-18 21:38:17", beijingDateTimeLabel("2026-12-18T21:38:17+08:00"))
        assertEquals("原始文本", beijingDateTimeLabel("原始文本"))
    }
}
