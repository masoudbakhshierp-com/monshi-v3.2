package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.ui.screens.ManagerLoginScreen
import com.example.ui.screens.PanelConnectionScreen
import com.example.ui.theme.ZomorrodManagerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PreLoginOnboardingFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `first launch renders full-screen PanelConnectionScreen and transitions to ManagerLoginScreen after valid connect`() {
        var connectedUrl = ""

        composeTestRule.setContent {
            var isPanelConfigured by remember { mutableStateOf(false) }
            var panelUrl by remember { mutableStateOf("") }
            var editingPanel by remember { mutableStateOf(false) }

            ZomorrodManagerTheme {
                if (!isPanelConfigured || editingPanel) {
                    PanelConnectionScreen(
                        initialPanelUrl = panelUrl,
                        currentSupabaseHost = if (isPanelConfigured) "demo.supabase.co" else "",
                        isServerConfigured = isPanelConfigured,
                        isConnecting = false,
                        testResult = null,
                        canNavigateBack = isPanelConfigured,
                        onBackToLogin = { editingPanel = false },
                        onTestPanelConnection = {},
                        onConnectAndSavePanel = { url ->
                            connectedUrl = url
                            panelUrl = url
                            isPanelConfigured = true
                            editingPanel = false
                        }
                    )
                } else {
                    ManagerLoginScreen(
                        initialEmail = "admin@yaselectrical.ir",
                        panelUrl = panelUrl,
                        supabaseHost = "demo.supabase.co",
                        isServerConfigured = isPanelConfigured,
                        isLoading = false,
                        errorMessage = null,
                        onSignIn = { _, _ -> },
                        onOpenPanelConnection = { editingPanel = true }
                    )
                }
            }
        }

        // First launch shows full-screen panel connection, NOT login card, NOT back button, and NOT panel test button
        composeTestRule.onNodeWithTag("panel_connection_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("test_panel_connection_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("back_to_login_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("manager_login_button").assertDoesNotExist()

        // Enter panel URL and confirm connection
        composeTestRule.onNodeWithTag("panel_url_input").performScrollTo().performTextInput("https://panel.yas.ir")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_panel_url_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("https://panel.yas.ir", connectedUrl)

        // Transitions cleanly to factory manager login screen
        composeTestRule.onNodeWithTag("manager_login_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("panel_connection_screen").assertDoesNotExist()

        // Clicking change panel strip opens full-screen connection page with back button
        composeTestRule.onNodeWithTag("open_supabase_config_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("panel_connection_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("back_to_login_button").performScrollTo().assertIsDisplayed()

        // Back button returns cleanly to login screen
        composeTestRule.onNodeWithTag("back_to_login_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manager_login_button").performScrollTo().assertIsDisplayed()
    }
}
