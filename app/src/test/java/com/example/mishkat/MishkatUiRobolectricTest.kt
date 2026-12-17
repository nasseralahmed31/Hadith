package com.example.mishkat

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MishkatUiRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app launches renders Arabic home triggers random hadith navigates encyclopedia search and dark mode`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_search_bar").assertIsDisplayed()

        // Scroll to Random Hadith button in Home LazyColumn and click it
        composeTestRule.onNodeWithTag("home_list")
            .performScrollToNode(hasTestTag("random_hadith_btn"))
        composeTestRule.onNodeWithTag("random_hadith_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("random_hadith_btn").performClick()
        composeTestRule.waitForIdle()

        // Navigate to Encyclopedia and verify categories
        composeTestRule.onNodeWithTag("nav_tab_encyclopedia").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("الموسوعة الحديثية الموضوعية").assertIsDisplayed()

        // Navigate to Search and type a query
        composeTestRule.onNodeWithTag("nav_tab_search").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("search_input").performTextInput("إنما الأعمال بالنيات")
        composeTestRule.mainClock.advanceTimeBy(1500)
        composeTestRule.waitForIdle()

        // Navigate to Settings and switch Dark & Light modes
        composeTestRule.onNodeWithTag("nav_tab_settings").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("theme_chip_dark").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("theme_chip_light").performClick()
        composeTestRule.waitForIdle()
    }
}
