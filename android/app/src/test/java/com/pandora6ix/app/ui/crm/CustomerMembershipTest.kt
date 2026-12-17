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
}
