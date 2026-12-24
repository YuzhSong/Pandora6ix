package com.pandora6ix.app.ui.crm

import com.pandora6ix.app.data.CustomerProfile
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Test

class CustomerRecordViewsTest {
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
