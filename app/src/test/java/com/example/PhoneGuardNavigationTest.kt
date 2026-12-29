package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h640dp-xxhdpi")
class PhoneGuardNavigationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun productionAuthAndNavigationFlow_hasNoDemoOrDefaultPin_andVerifiesCustomPin() {
        // Wait for initial screen to appear (Onboarding or Auth)
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("onboarding_primary_button").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithTag("auth_tab_register").fetchSemanticsNodes().isNotEmpty()
        }

        // Step through onboarding if shown
        if (composeRule.onAllNodesWithTag("onboarding_primary_button").fetchSemanticsNodes().isNotEmpty()) {
            repeat(3) {
                composeRule.onNodeWithTag("onboarding_primary_button").performScrollTo().performClick()
                composeRule.waitForIdle()
            }
            composeRule.waitUntil(timeoutMillis = 5000) {
                composeRule.onAllNodesWithTag("auth_tab_register").fetchSemanticsNodes().isNotEmpty()
            }
        }

        // Confirm demo button is completely removed and Google Sign-In is visible
        assertTrue(composeRule.onAllNodesWithTag("auth_demo_button").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("auth_google_sign_in_button").performScrollTo().assertIsDisplayed()

        // Create a real local owner account with a custom private PIN (5831)
        composeRule.onNodeWithTag("auth_tab_register").performScrollTo().performClick()
        composeRule.onNodeWithTag("auth_name_input").performScrollTo().performTextInput("Samuel Owner")
        composeRule.onNodeWithTag("auth_email_input").performScrollTo().performTextInput("owner@samfundgadgets.com")
        composeRule.onNodeWithTag("auth_password_input").performScrollTo().performTextInput("Str0ngPass!")
        composeRule.onNodeWithTag("auth_pin_input").performScrollTo().performTextInput("5831")
        composeRule.onNodeWithTag("auth_submit_button").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("hero_locate_cta").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("PROTECTION STATUS").assertIsDisplayed()

        // Locate tab
        composeRule.onNodeWithTag("nav_locate").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("locate_lock_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Locate My Phone").assertIsDisplayed()

        // Verify PIN gate rejects legacy demo PIN (2468) and accepts custom PIN (5831)
        composeRule.onNodeWithTag("locate_lock_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("pin_key_2").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("pin_key_2").performClick()
        composeRule.onNodeWithTag("pin_key_4").performClick()
        composeRule.onNodeWithTag("pin_key_6").performClick()
        composeRule.onNodeWithTag("pin_key_8").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("pin_dialog_cancel").fetchSemanticsNodes().isNotEmpty()
        }
        // Enter custom owner PIN 5831
        composeRule.onNodeWithTag("pin_key_5").performClick()
        composeRule.onNodeWithTag("pin_key_8").performClick()
        composeRule.onNodeWithTag("pin_key_3").performClick()
        composeRule.onNodeWithTag("pin_key_1").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("pin_dialog_cancel").fetchSemanticsNodes().isEmpty()
        }

        // History tab
        composeRule.onNodeWithTag("nav_history").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Location History").assertIsDisplayed()

        // Alerts tab
        composeRule.onNodeWithTag("nav_alerts").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Security Alerts").assertIsDisplayed()

        // Profile tab — verify no Reset Demo button exists
        composeRule.onNodeWithTag("nav_profile").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Profile & Settings").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("settings_reset_demo").fetchSemanticsNodes().isEmpty())

        // Back to Dashboard -> Pair & Connect Devices screen shows Google Sign-In & consent pairing
        composeRule.onNodeWithTag("nav_dashboard").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("dashboard_lazy_list").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("dashboard_lazy_list").performScrollToNode(hasTestTag("qa_register_device"))
        composeRule.onNodeWithTag("qa_register_device").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("pair_tab_controller").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Pair & Connect Devices").assertIsDisplayed()
        composeRule.onNodeWithTag("screen_back_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("dashboard_lazy_list").fetchSemanticsNodes().isNotEmpty()
        }

        // Report Stolen -> Submit -> Custom PIN 5831 creates case -> Back
        composeRule.onNodeWithTag("dashboard_lazy_list").performScrollToNode(hasTestTag("qa_report_stolen"))
        composeRule.onNodeWithTag("qa_report_stolen").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("stolen_submit_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("stolen_submit_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("pin_key_5").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("pin_key_5").performClick()
        composeRule.onNodeWithTag("pin_key_8").performClick()
        composeRule.onNodeWithTag("pin_key_3").performClick()
        composeRule.onNodeWithTag("pin_key_1").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("stolen_share_report").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("screen_back_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5000) {
            composeRule.onAllNodesWithTag("dashboard_lazy_list").fetchSemanticsNodes().isNotEmpty()
        }
    }
}
