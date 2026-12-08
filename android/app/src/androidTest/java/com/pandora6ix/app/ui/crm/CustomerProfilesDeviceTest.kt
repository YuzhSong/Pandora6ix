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
import com.pandora6ix.app.data.CustomerRepository
import com.pandora6ix.app.data.SessionStore
import com.pandora6ix.app.ui.theme.PandoraTheme
import com.pandora6ix.app.ui.theme.appThemes
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Uses the isolated avatarQa app and an unavailable loopback endpoint, never cloud data. */
class CustomerProfilesDeviceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun unavailableCustomerListHasOpaqueBackgroundAndWorkingRetryAndBack() =
        checkUnavailablePage(null, "crm-list-error.png")

    @Test fun unavailableCustomerDetailHasOpaqueBackgroundAndWorkingRetryAndBack() =
        checkUnavailablePage("unavailable-customer", "crm-detail-error.png")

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
        compose.onNodeWithText("客户档案").assertIsDisplayed()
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
