package com.pandora6ix.app.ui.crm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.platform.app.InstrumentationRegistry
import com.pandora6ix.app.data.*
import com.pandora6ix.app.ui.components.*
import com.pandora6ix.app.ui.calendar.TaskRecipientChip
import com.pandora6ix.app.ui.theme.*
import java.io.File
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Stateless production UI with local samples; no accounts, network or production data. */
class CrmThemeDeviceTest {
    @get:Rule val compose = createComposeRule()
    private val customer = CustomerSummary("sample", "张女士", ownerName="李明", membershipTier="金卡")
    private val ownerCandidates = listOf(
        RecipientDto("first", "李明", departmentId = "service", departmentName = "客户服务部",
            orgUnitId = "team", organizationName = "服务一组"),
        RecipientDto("second", "王芳", departmentId = "service", departmentName = "客户服务部",
            orgUnitId = "team", organizationName = "服务一组"))
    private val profile = CustomerProfile("sample", "张女士", ownerName="李明", customerType="PERSONAL", source="MALL",
        serviceInstruction="确认来访时间，并提前准备会议资料。", details=buildJsonObject {
            put("membershipTier","金卡"); put("membershipNumber","M-2026-010"); put("phone","13800000000"); put("email","sample@example.test")
        })

    @Test fun compactSearchAndOwnerFirstRecipientSelection() {
        var keyword by mutableStateOf("")
        var value by mutableStateOf(CustomerTaskAssignmentDto("sample",1,"",emptyList()))
        var manual by mutableStateOf(emptyList<String>())
        var searches = 0
        compose.setContent {
            PandoraTheme(appThemes.first()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PandoraSpacing.space16),
                    verticalArrangement = Arrangement.spacedBy(PandoraSpacing.space8)) {
                    CustomerAssignmentSearch(keyword, { keyword = it }, { searches++ })
                    Column(Modifier.testTag("assignment-editor")) {
                        CustomerAssignmentEditor(value,ownerCandidates, false, {}, { value = it })
                    }
                    customerTaskRecipientIds(manual, value.ownerUserId).forEach { id ->
                        TaskRecipientChip(id, id == value.ownerUserId,
                            { manual = toggleCustomerTaskRecipient(manual, id, value.ownerUserId) }, Modifier.testTag("recipient-$id"))
                    }
                    PandoraButton("添加其他接收人", { manual = toggleCustomerTaskRecipient(manual, "other", value.ownerUserId) })
                }
            }
        }
        compose.onNodeWithText("客户名称").assertDoesNotExist()
        val search = compose.onNodeWithContentDescription("搜索客户")
        search.assertHeightIsEqualTo(48.dp).assertWidthIsEqualTo(48.dp).performClick()
        compose.onNodeWithText("搜索客户").performTextInput("张")
        compose.onNode(hasSetTextAction() and hasText("张")).performImeAction()
        compose.runOnIdle { assertEquals(2, searches) }
        compose.onNodeWithText("从本次任务接收人中选择一位").assertDoesNotExist()
        compose.onNodeWithText("请先选择任务接收人").assertDoesNotExist()
        compose.onNodeWithContentDescription("服务说明").assertTextEquals("")
        expandOwnerGroups()
        compose.onNodeWithText("李明").performScrollTo().performClick()
        compose.onNodeWithTag("recipient-first").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("添加其他接收人").performScrollTo().performClick()
        compose.onNodeWithTag("recipient-other").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("王芳").performScrollTo().performClick()
        compose.onNodeWithTag("recipient-first").assertDoesNotExist()
        compose.onNodeWithTag("recipient-second").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("recipient-other").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("second"),customerTaskRecipientIds(manual,value.ownerUserId)) }
    }

    @Test fun existingCustomerOwnerIsDisplayedAndLockedWithoutRequiringCandidateMembership() {
        val value = CustomerTaskAssignmentDto("sample", 1, "first", emptyList())
        var manual by mutableStateOf(emptyList<String>())
        compose.setContent {
            PandoraTheme(appThemes.first()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PandoraSpacing.space16)) {
                    CustomerAssignmentEditor(value, ownerCandidates.filter { it.id != "first" }, false, {}, {},
                        assignedOwnerId = "first", assignedOwnerName = "李明")
                    customerTaskRecipientIds(manual, value.ownerUserId).forEach { id ->
                        TaskRecipientChip(id, id == value.ownerUserId,
                            { manual = toggleCustomerTaskRecipient(manual, id, value.ownerUserId) }, Modifier.testTag("recipient-$id"))
                    }
                    PandoraButton("添加其他接收人", { manual = listOf("other") })
                }
            }
        }
        compose.onNodeWithText("李明").assertIsNotEnabled()
        compose.onNodeWithText("王芳").assertDoesNotExist()
        compose.onNodeWithText("客户服务部").assertDoesNotExist()
        compose.onNodeWithTag("recipient-first").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("添加其他接收人").performScrollTo().performClick()
        compose.onNodeWithTag("recipient-other").performScrollTo().assertIsEnabled()
        compose.onNodeWithTag("recipient-first").assertIsNotEnabled()
    }

    @Test fun allThemesRenderBoundedDirectoryAndLinkedCustomerActions() {
        var theme by mutableStateOf(appThemes.first())
        var detail by mutableStateOf(false)
        var narrow by mutableStateOf(false)
        var fontScale by mutableFloatStateOf(1f)
        var opened=0
        var searched=0
        compose.setContent {
            PandoraTheme(theme) {
                val density=LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density,fontScale)) {
                    Box(Modifier.fillMaxSize().background(theme.colors.appBackground),contentAlignment=Alignment.TopCenter) {
                        Box(Modifier.width(if(narrow) 320.dp else 380.dp).fillMaxHeight().testTag("crm-viewport")) {
                            if(!detail) CustomerDirectoryContent(
                                CustomerDirectoryUiState(CustomerCapabilities(true,true,true),"subordinates","",
                                    CustomerPage(listOf(customer),"next"),null,1),
                                onBack={},onScope={},onKeyword={ if (it == "@") searched++ },onRetry={},
                                onCustomer={assertEquals("sample",it);opened++},onPrevious={},onNext={})
                            else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PandoraSpacing.space16),
                                verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space16)) {
                                CustomerProfilesEntry({opened++})
                                CustomerProfileHeader(profile)
                                LinkedCustomerButton({opened++})
                                CustomerProfileFields(profile)
                            }
                        }
                    }
                }
            }
        }
        appThemes.forEach { candidate ->
            compose.runOnIdle { theme=candidate;detail=false }
            compose.onNodeWithText("@ 检索客户").assertHeightIsAtLeast(48.dp).performTextInput("@")
            compose.onNodeWithText("下属负责的客户").assertIsSelected()
            compose.onNode(hasText("张女士") and hasClickAction()).performScrollTo().performClick()
            save("${candidate.key}-directory")
            compose.runOnIdle { detail=true }
            compose.onNodeWithText("客户档案").performClick()
            compose.onNodeWithText("查看关联客户").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
            save("${candidate.key}-detail")
        }
        compose.runOnIdle { assertEquals(appThemes.size*3,opened);assertEquals(appThemes.size,searched);detail=false;narrow=true;fontScale=1.5f }
        compose.onNodeWithText("@ 检索客户").assertIsDisplayed()
        assertInsideViewport(compose.onNodeWithText("@ 检索客户"))
        save("narrow-large-text-directory")
    }

    @Test fun allThemesKeepOwnerAndGrantSelectionSingleAndAccessible() {
        var theme by mutableStateOf(appThemes.first())
        var fieldsOpen by mutableStateOf(true)
        var value by mutableStateOf(CustomerTaskAssignmentDto("sample",1,"first",listOf("phone"),"确认客户来访及会议时间"))
        var changes=0
        var narrow by mutableStateOf(false)
        compose.setContent {
            PandoraTheme(theme) {
                val density=LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density,if(narrow) 1.5f else 1f)) {
                    Box(Modifier.fillMaxSize().background(theme.colors.appBackground),contentAlignment=Alignment.TopCenter) {
                        Column(Modifier.width(if(narrow) 320.dp else 380.dp).fillMaxHeight().testTag("crm-viewport")
                            .verticalScroll(rememberScrollState()).padding(PandoraSpacing.space16),
                            verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space16)) {
                            CustomerSummaryCard(customer,{})
                            PandoraPanel(Modifier.fillMaxWidth(),tone=PandoraPanelTone.White) {
                                Column(verticalArrangement=Arrangement.spacedBy(PandoraSpacing.space16)) {
                                    Text("客户分配", style = PandoraTypography.labelLarge)
                                    CustomerAssignmentEditor(value,ownerCandidates.map { it.copy(displayName = if(it.id == "first") "李明 · 客户服务" else "王芳 · 业务负责人") },
                                        fieldsOpen,{fieldsOpen=!fieldsOpen},{value=it;changes++})
                                }
                            }
                        }
                    }
                }
            }
        }
        appThemes.forEach { candidate ->
            compose.runOnIdle { theme=candidate;value=value.copy(ownerUserId="first",visibleFields=listOf("phone"));changes=0;fieldsOpen=true }
            expandOwnerGroups()
            compose.onNodeWithText("王芳 · 业务负责人").performScrollTo().performClick()
            compose.onNodeWithText("王芳 · 业务负责人").assertIsSelected()
            compose.onNodeWithText("李明 · 客户服务").assertIsNotSelected()
            compose.onNodeWithText("手机号").performScrollTo().assertIsOn().performClick().assertIsOff()
            compose.runOnIdle { assertEquals(2,changes);assertEquals("second",value.ownerUserId);assertTrue(value.visibleFields.isEmpty()) }
            compose.onNodeWithText("手机号").performClick().assertIsOn()
            compose.runOnIdle { assertEquals(3,changes);assertEquals(listOf("phone"),value.visibleFields) }
            compose.onNodeWithText("选择可见信息（已选 1 项）").performScrollTo().performClick()
            compose.onNodeWithText("手机号").assertDoesNotExist()
            compose.onNodeWithText("选择可见信息（已选 1 项）").performClick()
            compose.onNodeWithText("手机号").performScrollTo().assertIsOn()
            save("${candidate.key}-grants")
            compose.onNode(hasText("张女士") and hasClickAction()).performScrollTo()
            save("${candidate.key}-allocation")
        }
        compose.runOnIdle { narrow=true }
        compose.onNodeWithText("王芳 · 业务负责人").performScrollTo().assertIsSelected()
        assertInsideViewport(compose.onNodeWithText("王芳 · 业务负责人"))
        save("narrow-large-text-allocation")
    }

    private fun assertInsideViewport(node: SemanticsNodeInteraction) {
        val outer=compose.onNodeWithTag("crm-viewport").fetchSemanticsNode().boundsInRoot
        val bounds=node.fetchSemanticsNode().boundsInRoot
        assertTrue(bounds.left>=outer.left && bounds.right<=outer.right)
    }

    private fun expandOwnerGroups() {
        listOf("客户服务部", "服务一组").forEach { label ->
            val row = compose.onNodeWithText(label).performScrollTo()
            if (row.fetchSemanticsNode().config[SemanticsProperties.StateDescription] == "已折叠") row.performClick()
        }
    }

    private fun save(name: String) {
        compose.waitForIdle()
        val root=InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)!!
        File(root,"crm-theme-$name.png").outputStream().use {
            compose.onNodeWithTag("crm-viewport").captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
        }
    }
}
