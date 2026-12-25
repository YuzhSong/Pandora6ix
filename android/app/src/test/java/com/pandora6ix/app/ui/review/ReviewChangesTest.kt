package com.pandora6ix.app.ui.review

import com.pandora6ix.app.data.ReviewActorDto
import com.pandora6ix.app.data.TagDto
import com.pandora6ix.app.data.TaskReviewDto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReviewChangesTest {
    private fun snapshot(fields: String) = Json.parseToJsonElement("""{"title":"巡店",$fields}""").jsonObject

    @Test fun showsClearedTextAndChangedTimeOnly() {
        val review = TaskReviewDto(
            id = "review",
            previousSnapshot = snapshot(""""description":"带样品","timeKind":"TIMED","startTime":"08:00:00","endTime":"10:00:00""""),
            submittedSnapshot = snapshot(""""description":null,"timeKind":"ALL_DAY"""")
        )
        assertEquals(listOf(
            ReviewChange("任务说明", "带样品", "无"),
            ReviewChange("时间", "08:00 – 10:00", "全天")
        ), reviewChanges(review, emptyList()))
    }

    @Test fun comparesMembershipAndPrimaryTagIndependentlyOfOrder() {
        val tags = listOf(TagDto("a", name = "门店"), TagDto("b", name = "销售"))
        val review = TaskReviewDto(
            id = "review",
            previousSnapshot = snapshot(""""recipientIds":["1","2"],"tagIds":["a","b"],"primaryTagId":"a""""),
            submittedSnapshot = snapshot(""""recipientIds":["2","1"],"tagIds":["b","a"],"primaryTagId":"a""""),
            previousRecipients = listOf(ReviewActorDto("1", "小王"), ReviewActorDto("2", "小李")),
            recipients = listOf(ReviewActorDto("3", "小张"))
        )
        assertEquals(emptyList<ReviewChange>(), reviewChanges(review, tags))
        val reassigned = review.copy(
            submittedSnapshot = snapshot(""""recipientIds":["3"],"tagIds":["b","a"],"primaryTagId":"b"""")
        )
        assertEquals(listOf(
            ReviewChange("执行人", "小王、小李", "小张"),
            ReviewChange("主标签", "门店", "销售")
        ), reviewChanges(reassigned, tags))
    }

    @Test fun noComparisonWithoutHistory() {
        assertNull(reviewChanges(TaskReviewDto(id = "first"), emptyList()))
    }
}
