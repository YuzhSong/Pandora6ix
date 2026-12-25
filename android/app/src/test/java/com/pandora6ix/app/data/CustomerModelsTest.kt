package com.pandora6ix.app.data

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class CustomerModelsTest {
    @Test fun contactConflictsShowTheRejectedField() {
        for (field in listOf("手机号", "邮箱", "手机号、邮箱", "该来源的客户编号")) {
            val message = "${field}已存在，请修改后保存。"
            assertEquals(message, ApiException(409, "CRM_DUPLICATE_CUSTOMERS", message).friendlyMessage())
        }
    }

    private val json=Json { ignoreUnknownKeys=true; explicitNulls=false; coerceInputValues=true }

    @Test fun employeeHidesMineAndFounderUsesRenamedLabels() {
        // 员工账号：无范围 tab；主管（非创始人）保留下属范围但文案不变。
        assertEquals(emptyList<String>(),customerScopes(CustomerCapabilities()).map { it.first })
        assertEquals(listOf("subordinates" to "下属负责的客户"),customerScopes(CustomerCapabilities(canViewSubordinates=true)))
        // 创始人：全部客户 / 本人跟进客户 / 下属跟进客户。
        assertEquals(listOf("all" to "全部客户","mine" to "本人跟进客户","subordinates" to "下属跟进客户"),
            customerScopes(CustomerCapabilities(true,true,true)))
    }

    @Test fun contactsCommandEncodesExpectedVersionAndContacts() {
        val command=CustomerContactsCommand(4L,listOf(
            CrmContactEntryDto("staff-a",listOf("phone"),"负责售后","2099-01-01T00:00:00Z"),
            CrmContactEntryDto("staff-b",emptyList(),"负责配送","2099-02-01T00:00:00Z")))
        val body=json.encodeToJsonElement(CustomerContactsCommand.serializer(),command).jsonObject
        assertEquals(4L,body["expectedVersion"]!!.jsonPrimitive.long)
        val contacts=body["contacts"]!!.jsonArray
        assertEquals(2,contacts.size)
        assertEquals("staff-a",contacts[0].jsonObject["userId"]!!.jsonPrimitive.content)
        assertEquals("负责售后",contacts[0].jsonObject["serviceInstruction"]!!.jsonPrimitive.content)
    }

    @Test fun createAndRecordCommandsUseBackendFieldNames() {
        val create=json.encodeToJsonElement(CustomerCreateCommand.serializer(),
            CustomerCreateCommand("客户","OTHER","BD-1",
                kotlinx.serialization.json.buildJsonObject {
                    put("phone","13800000000");put("sourceDetail","合作伙伴介绍")
                })).jsonObject
        assertFalse(create.containsKey("customerType"))
        assertEquals("BD-1",create["sourceCustomerId"]!!.jsonPrimitive.content)
        assertEquals("合作伙伴介绍",create["details"]!!.jsonObject["sourceDetail"]!!.jsonPrimitive.content)
        val followup=json.encodeToJsonElement(CustomerFollowupCommand.serializer(),
            CustomerFollowupCommand("req-1","2099-01-01T09:00:00Z","PHONE","已联系")).jsonObject
        assertEquals("PHONE",followup["method"]!!.jsonPrimitive.content)
        assertEquals("已联系",followup["content"]!!.jsonPrimitive.content)
        val activity=json.encodeToJsonElement(CustomerActivityCommand.serializer(),
            CustomerActivityCommand("VISIT","拜访客户","2099-01-02")).jsonObject
        assertEquals("VISIT",activity["activityType"]!!.jsonPrimitive.content)
        assertEquals("2099-01-02",activity["occurredOn"]!!.jsonPrimitive.content)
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
