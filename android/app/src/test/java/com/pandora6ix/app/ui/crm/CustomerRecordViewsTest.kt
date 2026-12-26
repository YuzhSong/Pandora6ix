package com.pandora6ix.app.ui.crm

import com.pandora6ix.app.data.CustomerProfile
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Test

class CustomerRecordViewsTest {
    @Test fun mergedOrdersAndShippingGrantsAreIndependentOfProfilePhone() {
        val profile = CustomerProfile("demo", "Demo", orderRecords = listOf(buildJsonObject { put("手机号", "test") }))
        assertEquals(listOf("followups", "orders"), customerRecordViews(profile).map { it.first })
        val fields = customerGrantSections.flatMap { it.second }
        assertEquals(23, fields.map { it.first }.distinct().size)
        assertEquals("收货电话", fields.toMap()["mall:手机号"])
        assertEquals("手机号", fields.toMap()["phone"])
        assertEquals(emptyList<String>(), fields.map { it.first }.filter { it in listOf(
            "records:activities", "mall:活动参与次数", "mall:未中奖次数", "mall:会员权益已省金额", "mall:会员备注") })
    }

    @Test fun historyIsTheOnlyViewWithoutOrders() {
        val profile = CustomerProfile("demo", "Demo", visibleFields = listOf("phone"))
        assertEquals(listOf("followups"), customerRecordViews(profile).map { it.first })
        assertEquals(listOf("followups"),
            customerRecordViews(profile.copy(visibleFields = listOf("records:followups", "records:activities"))).map { it.first })
    }

    @Test fun explicitlyReturnedEmptyOrdersStillHaveAView() {
        val profile = CustomerProfile("demo", "Demo", details = buildJsonObject {
            put("mallRecords", buildJsonArray { })
        }, visibleFields = listOf("records:followups"))
        assertEquals(listOf("followups", "orders"), customerRecordViews(profile).map { it.first })
    }

    @Test fun activityOnlyGrantHasTheUnifiedHistoryView() {
        val profile = CustomerProfile("demo", "Demo", visibleFields = listOf("records:activities"))
        assertEquals(listOf("followups"), customerRecordViews(profile).map { it.first })
    }
}
