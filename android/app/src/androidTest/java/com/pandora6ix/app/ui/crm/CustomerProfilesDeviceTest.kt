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
import com.pandora6ix.app.data.CustomerSummary
import com.pandora6ix.app.data.CustomerCapabilities
import androidx.compose.runtime.mutableStateOf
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
        val keyword = mutableStateOf("")
        val customers = mutableStateOf<List<CustomerSummary>?>(null)
        compose.setContent {
            PandoraTheme {
                CustomerDirectoryContent(
                    CustomerDirectoryUiState(null, "mine", keyword.value, customers.value, null),
                    onBack = {}, onScope = {}, onKeyword = { keyword.value = it }, onRetry = {}, onCustomer = {},
                )
            }
        }
        compose.onNode(hasSetTextAction()).performClick()
        compose.onNode(isPopup()).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextInput("@")
        compose.runOnIdle { customers.value = emptyList() }
        compose.onNode(hasSetTextAction()).performTextInput("客户")
        compose.onNode(hasSetTextAction()).assertTextEquals("@客户").assertIsFocused()
        compose.runOnIdle { customers.value = null }
        compose.onNode(hasSetTextAction()).performTextInput("甲")
        compose.onNode(hasSetTextAction()).assertTextEquals("@客户甲").assertIsFocused()
        compose.runOnIdle { customers.value = listOf(CustomerSummary("a", "客户甲")) }
        compose.onNodeWithText("完成").performClick()
        compose.onNodeWithText("下一页").assertDoesNotExist()
    }

    @Test fun customerSearchExpandsContactsAndFiltersByOwnershipAndMembership() {
        val keyword = mutableStateOf("")
        val ownership = mutableStateOf("all")
        val memberFilter = mutableStateOf<Boolean?>(null)
        var openedCustomer: String? = null
        val customers = listOf(
            CustomerSummary("sea", "星海科技", ownerUserId = "manager", ownerName = "林经理", isMember = true),
            CustomerSummary("hill", "远山设计", isMember = false),
        )
        compose.setContent {
            PandoraTheme {
                CustomerDirectoryContent(
                    CustomerDirectoryUiState(CustomerCapabilities(true, true, true), ownership.value, keyword.value,
                        customers, null, memberFilter.value),
                    onBack = {}, onScope = { ownership.value = it }, onKeyword = { keyword.value = it },
                    onRetry = {}, onCustomer = { openedCustomer = it }, onMembership = { memberFilter.value = it },
                )
            }
        }
        compose.onNodeWithText("我负责的客户").assertDoesNotExist()
        compose.onNodeWithText("筛选").performClick()
        compose.onNodeWithText("下属负责的客户").performClick()
        compose.onNodeWithText("筛选 (1)").performClick()
        compose.onNode(hasText("会员") and hasAnyAncestor(isPopup())).performClick()
        compose.runOnIdle {
            assertEquals("subordinates", ownership.value)
            assertEquals(true, memberFilter.value)
        }

        compose.onNode(hasSetTextAction()).performTextInput("@")
        val searchPopup = hasAnyAncestor(isPopup())
        val customerInPopup = hasText("星海科技") and searchPopup
        compose.onNode(hasText("未分配") and searchPopup).assertDoesNotExist()
        compose.onNode(customerInPopup).assertDoesNotExist()
        compose.onNode(hasText("林经理") and searchPopup).performClick()
        compose.onNode(customerInPopup).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("sea", openedCustomer) }
    }

    @Test fun longCustomerGroupScrollsWithoutHidingTheNextGroup() {
        val keyword = mutableStateOf("")
        val customers = List(12) { index ->
            CustomerSummary("group-$index", "客户$index", ownerUserId = "a", ownerName = "第一组")
        } + CustomerSummary("other", "其他客户", ownerUserId = "b", ownerName = "第二组")
        compose.setContent {
            PandoraTheme {
                CustomerDirectoryContent(
                    CustomerDirectoryUiState(null, "mine", keyword.value, customers, null),
                    onBack = {}, onScope = {}, onKeyword = { keyword.value = it }, onRetry = {}, onCustomer = {},
                )
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput("@")
        val inPopup = hasAnyAncestor(isPopup())
        compose.onNode(hasText("第一组") and inPopup).performClick()
        compose.onNode(hasText("第二组") and inPopup).assertIsDisplayed()
        compose.onNode(hasScrollToNodeAction() and inPopup).performScrollToNode(hasText("客户11"))
        compose.onNode(hasText("客户11") and inPopup).assertIsDisplayed()
        compose.onNode(hasText("第二组") and inPopup).performClick()
        compose.onNode(hasText("其他客户") and inPopup).assertIsDisplayed()
        compose.onNode(hasText("客户11") and inPopup).assertDoesNotExist()
    }

    @Test fun letterIndexJumpsToPinyinSectionAndShowsBubbleWhileDragging() {
        val customers = listOf(CustomerSummary("z", "张女士"), CustomerSummary("a", "Alice")) +
            List(8) { CustomerSummary("b$it", "北京$it") }
        compose.setContent {
            PandoraTheme {
                CustomerDirectoryContent(
                    CustomerDirectoryUiState(null, "mine", "", customers, null),
                    onBack = {}, onScope = {}, onKeyword = {}, onRetry = {}, onCustomer = {},
                )
            }
        }
        compose.onNodeWithText("Alice").assertIsDisplayed()
        val index = compose.onNodeWithTag("customer-letter-index")
        index.performTouchInput { down(center); moveTo(bottomCenter.copy(y = height * 25.5f / 27)) }
        compose.onNode(hasText("Z") and hasAnyAncestor(hasTestTag("customer-letter-bubble"))).assertIsDisplayed()
        index.performTouchInput { up() }
        compose.onNodeWithTag("customer-letter-bubble").assertDoesNotExist()
        compose.onNodeWithText("张女士").assertIsDisplayed()
    }

    @Test fun unavailableCustomerListHasOpaqueBackgroundAndWorkingRetryAndBack() =
        checkUnavailablePage(null, "crm-list-error.png")

    @Test fun unavailableCustomerDetailHasOpaqueBackgroundAndWorkingRetryAndBack() =
        checkUnavailablePage("unavailable-customer", "crm-detail-error.png")

    @Test fun profileKeepsTopNavigationWithoutSecondaryFilterAndOpensOriginalRecord() {
        val profile = CustomerProfile("customer-1", "测试客户", visibleFields = listOf("records:followups"))
        val event = buildJsonObject {
            put("id", "F:followup-1")
            put("type", "FOLLOWUP")
            put("recordId", "followup-1")
            put("title", "确认服务时间")
        }
        var opened: Pair<String, String>? = null
        compose.setContent {
            PandoraTheme {
                CustomerDetailContent(
                    CustomerDetailUiState(profile, null, "profile", CustomerRecordPage(listOf(event)), false, 1),
                    onBack = {}, onRetry = {}, onSection = {}, onPrevious = {}, onNext = {},
                    onEvent = { type, id -> opened = type to id },
                )
            }
        }
        compose.onNodeWithText("刷新").assertDoesNotExist()
        compose.onNodeWithText("客户资料").assertIsDisplayed()
        compose.onNodeWithText("跟进记录").assertIsDisplayed()
        compose.onNodeWithText("活动记录").assertDoesNotExist()
        compose.onNodeWithText("筛选：", substring = true).assertDoesNotExist()
        compose.onNodeWithText("全部").assertDoesNotExist()
        compose.onNodeWithText("权益使用").assertDoesNotExist()
        compose.onNodeWithText("订单").assertDoesNotExist()
        compose.onNodeWithText("查看原记录").performScrollTo().performClick()
        compose.runOnIdle {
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
