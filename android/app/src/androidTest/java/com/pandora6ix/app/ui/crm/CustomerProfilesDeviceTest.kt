package com.pandora6ix.app.ui.crm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.pandora6ix.app.data.ApiClient
import com.pandora6ix.app.data.CustomerProfile
import com.pandora6ix.app.data.CustomerRecordPage
import com.pandora6ix.app.data.CustomerRepository
import com.pandora6ix.app.data.SessionStore
import com.pandora6ix.app.ui.theme.PandoraTheme
import com.pandora6ix.app.ui.theme.appThemes
import java.io.File
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Uses the isolated avatarQa app and an unavailable loopback endpoint, never cloud data. */
class CustomerProfilesDeviceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun customerSearchRetainsTextAcrossLoadingAndResultChanges() {
        val keyword=androidx.compose.runtime.mutableStateOf("")
        val page=androidx.compose.runtime.mutableStateOf<com.pandora6ix.app.data.CustomerPage?>(null)
        compose.setContent {
            PandoraTheme {
                CustomerDirectoryContent(
                    CustomerDirectoryUiState(null,"mine",keyword.value,page.value,null,1),
                    onBack={},onScope={},onKeyword={keyword.value=it},onRetry={},onCustomer={},onPrevious={},onNext={})
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput("@")
        compose.runOnIdle { page.value=com.pandora6ix.app.data.CustomerPage(totalCount=0,totalPages=1) }
        compose.onNode(hasSetTextAction()).performTextInput("客户")
        compose.onNode(hasSetTextAction()).assertTextEquals("@客户").assertIsFocused()
        compose.runOnIdle { page.value=null }
        compose.onNode(hasSetTextAction()).performTextInput("甲")
        compose.onNode(hasSetTextAction()).assertTextEquals("@客户甲").assertIsFocused()
        compose.runOnIdle {
            page.value=com.pandora6ix.app.data.CustomerPage(
                List(10) { com.pandora6ix.app.data.CustomerSummary("customer-$it","客户$it") },
                nextCursor="next",totalCount=151,totalPages=16)
        }
        compose.onNodeWithText("1/16").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("上一页").assertIsNotEnabled()
        compose.onNodeWithText("下一页").assertIsEnabled()
    }

    @Test fun unavailableCustomerListHasOpaqueBackgroundAndWorkingRetryAndBack() =
        checkUnavailablePage(null, "crm-list-error.png")

    @Test fun unavailableCustomerDetailHasOpaqueBackgroundAndWorkingRetryAndBack() =
        checkUnavailablePage("unavailable-customer", "crm-detail-error.png")

    @Test fun timelineShowsGrantedFilterAndOpensTheOriginalRecord() {
        val profile = CustomerProfile("customer-1", "测试客户", visibleFields = listOf("records:followups"))
        val event = buildJsonObject {
            put("id", "F:followup-1")
            put("type", "FOLLOWUP")
            put("recordId", "followup-1")
            put("title", "确认服务时间")
        }
        var filter: String? = null
        var opened: Pair<String, String>? = null
        compose.setContent {
            PandoraTheme {
                CustomerDetailContent(
                    CustomerDetailUiState(profile, null, "timeline", CustomerRecordPage(listOf(event)), false, 1),
                    onBack = {}, onRetry = {}, onSection = {}, onPrevious = {}, onNext = {},
                    onTimelineType = { filter = it },
                    onEvent = { type, id -> opened = type to id },
                )
            }
        }
        compose.onNodeWithText("刷新").assertDoesNotExist()
        compose.onNode(hasText("跟进", substring = false) and hasClickAction()).performClick()
        compose.onNodeWithText("权益使用").assertDoesNotExist()
        compose.onNodeWithText("订单").assertDoesNotExist()
        compose.onNodeWithText("查看原记录").performClick()
        compose.runOnIdle {
            assertEquals("FOLLOWUP", filter)
            assertEquals("FOLLOWUP" to "followup-1", opened)
        }
    }

    private fun checkUnavailablePage(customerId: String?, screenshot: String) {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val repository=CustomerRepository(ApiClient(SessionStore(instrumentation.context), "https://127.0.0.1:1/api/v1"))
        var returned=false
        compose.setContent {
            PandoraTheme {
                // An uncovered page immediately exposes magenta, including the empty lower half.
                Box(Modifier.fillMaxSize().background(Color.Magenta)) {
                    CustomerProfilesScreen(repository, onBack={returned=true}, initialCustomerId=customerId)
                }
            }
        }
        awaitRetry()
        compose.onNodeWithText("客户").assertIsDisplayed()
        assertBackgroundAndSave(screenshot)
        compose.onNodeWithText("重试").performClick()
        awaitRetry()
        assertBackgroundAndSave(screenshot)
        compose.onNodeWithContentDescription("返回").performClick()
        compose.runOnIdle { assertTrue(returned) }
    }

    private fun awaitRetry() {
        compose.waitUntil(10_000) { compose.onAllNodesWithText("重试").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("重试").assertIsDisplayed()
    }

    private fun assertBackgroundAndSave(name: String) {
        val image=compose.onRoot().captureToImage()
        val pixels=image.toPixelMap()
        val expected=appThemes.first().colors.appBackground.toArgb()
        assertEquals(expected,pixels[2,pixels.height-2].toArgb())
        assertEquals(expected,pixels[pixels.width-3,pixels.height-2].toArgb())
        val directory=InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)!!
        File(directory,name).outputStream().use { image.asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) }
    }
}
