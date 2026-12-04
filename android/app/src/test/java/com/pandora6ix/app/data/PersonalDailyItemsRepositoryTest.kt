package com.pandora6ix.app.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalDailyItemsRepositoryTest {
    @Test fun migrationPreservesOnlyMissingLocalIds() {
        val old = DailyItem("same", "2026-12-04", "Old local copy")
        val new = DailyItem("new", "2026-12-05", "Still local")
        val remote = DailyItem("same", "2026-12-04", "Newer cloud copy", done = true)
        assertEquals(listOf(new), pendingMigration(listOf(old, new, new), listOf(remote)))
    }

    @Test fun newIncompleteItemExplicitlySendsFalseToBackend() {
        val encoded = Json { encodeDefaults = false; explicitNulls = false }
            .encodeToString(DailyItemWrite(DailyItem("id", "2026-12-04", "First todo")))
        assertTrue(encoded.contains("\"done\":false"))
        assertTrue(encoded.contains("\"endDate\":\"2026-12-04\""))
    }
}
