package com.pandora6ix.app.ui.crm

import com.pandora6ix.app.data.CustomerProfile
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Test

class CustomerRecordViewsTest {
    @Test fun timelineAlwaysAvailableButFollowupsNeedGrant() {
        val profile = CustomerProfile("demo", "Demo", visibleFields = listOf("phone"))
        assertEquals(listOf("timeline"), customerRecordViews(profile, false).map { it.first })
        assertEquals(listOf("timeline", "followups"), customerRecordViews(profile, true).map { it.first })
        assertEquals(listOf("timeline", "followups"),
            customerRecordViews(profile.copy(visibleFields = listOf("records:followups")), false).map { it.first })
    }

    @Test fun explicitlyReturnedEmptyOrdersStillHaveAView() {
        val profile = CustomerProfile("demo", "Demo", details = buildJsonObject {
            put("mallRecords", buildJsonArray { })
        }, visibleFields = listOf("records:followups"))
        assertEquals(listOf("timeline", "followups", "orders"), customerRecordViews(profile, false).map { it.first })
    }

    @Test fun activityOnlyGrantDoesNotExposeFollowupView() {
        val profile = CustomerProfile("demo", "Demo", visibleFields = listOf("records:activities"))
        assertEquals(listOf("timeline"), customerRecordViews(profile, false).map { it.first })
    }
}
