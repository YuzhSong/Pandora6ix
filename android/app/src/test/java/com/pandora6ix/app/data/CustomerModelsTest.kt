package com.pandora6ix.app.data

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class CustomerModelsTest {
    private val json=Json { ignoreUnknownKeys=true; explicitNulls=false; coerceInputValues=true }

    @Test fun promotionAddsSubordinateScopeAndDemotionRemovesIt() {
        assertEquals(listOf("mine"),customerScopes(CustomerCapabilities()).map { it.first })
        assertEquals(listOf("mine","subordinates"),customerScopes(CustomerCapabilities(canViewSubordinates=true)).map { it.first })
        assertEquals(listOf("all","mine","subordinates"),customerScopes(CustomerCapabilities(true,true,true)).map { it.first })
    }

    @Test fun redactedProfileDoesNotRequireOrInventHiddenFields() {
        val profile=json.decodeFromString<CustomerProfile>("""{"id":"c","name":"Customer","ownerUserId":"staff","ownerName":"Employee","visibleFields":["phone"],"details":{"phone":"123"}}""")
        assertEquals("Employee",profile.ownerName)
        assertNull(profile.details["membershipTier"])
        assertEquals("123",profile.details["phone"]?.jsonPrimitive?.content)
    }

    @Test fun newTaskPayloadKeepsCustomerAssignmentSeparateFromDescription() {
        val command=TaskCreateDto("DELEGATED","Visit",priorityLevel=3,timeKind="ALL_DAY",startDate="2099-01-01",endDate="2099-01-01",
            recipientIds=listOf("staff","other"),customerAssignment=CustomerTaskAssignmentDto("c",7,"staff",listOf("phone")))
        val body=json.encodeToJsonElement(TaskCreateDto.serializer(),command).jsonObject
        assertEquals("staff",body["customerAssignment"]!!.jsonObject["ownerUserId"]!!.jsonPrimitive.content)
        assertFalse(body.containsKey("description"))
        assertEquals(listOf("staff","other"),command.recipientIds)
    }

    @Test fun customerTaskUsesOrdinaryCalendarDatesOwnersAndPrimaryTag() {
        val task=TaskDto("task",kind="DELEGATED",title="Visit",description="Meet customer",customerId="customer",
            startDate="2099-01-02",endDate="2099-01-02",timeKind="TIMED",startTime="09:00",endTime="10:00",
            primaryTagId="visit",tags=listOf(TagDto("visit",name="拜访客户",colorHex="#69AFA3")),displayColor="#69AFA3",
            authorizedAssignments=listOf(AssignmentDto("assignment",recipientUserId="staff",recipientName="Employee")))
        val item=task.toTaskItem()
        assertEquals("Visit",item.title)
        assertEquals(540,item.startMinute)
        assertEquals(600,item.endMinute)
        assertEquals("staff",item.assignments.single().recipientUserId)
        assertEquals("#69AFA3",item.displayColorHex)
        assertEquals("拜访客户",item.tags.first().name)
    }
}
