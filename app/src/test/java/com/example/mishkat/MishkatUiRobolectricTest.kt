package com.example.mishkat

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.ui.MainViewModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun `app launches renders Arabic home navigates all 5 tabs and toggles theme`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_search_bar").assertIsDisplayed()

        // Scroll to Random Hadith button in Home LazyColumn and click it
        composeTestRule.onNodeWithTag("home_list")
            .performScrollToNode(hasTestTag("random_hadith_btn"))
        composeTestRule.onNodeWithTag("random_hadith_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("random_hadith_btn").performClick()
        composeTestRule.waitForIdle()

        // Navigate across 5-tab bar: Encyclopedia -> Collections -> Saved -> Search
        composeTestRule.onNodeWithTag("nav_tab_encyclopedia").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("الموسوعة الحديثية الموضوعية").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_tab_collections").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("collections_screen").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_tab_saved").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("saved_screen").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_tab_search").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("search_input").performTextInput("إنما الأعمال بالنيات")
        composeTestRule.mainClock.advanceTimeBy(1500)
        composeTestRule.waitForIdle()

        // Navigate to Home -> Settings via home_settings_btn and toggle Dark & Light modes
        composeTestRule.onNodeWithTag("nav_tab_home").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_settings_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("theme_chip_dark").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("theme_chip_light").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun `hadith detail screen renders separated isnad and matn without duplication`() {
        val sampleIsnad = "حَدَّثَنَا عَبْدُ اللَّهِ، عَنْ أَبِي هُرَيْرَةَ، قَالَ: قَالَ رَسُولُ اللَّهِ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ:"
        val sampleMatn = "مَنْ كَانَ يُؤْمِنُ بِاللَّهِ وَالْيَوْمِ الآخِرِ فَلْيَقُلْ خَيْرًا أَوْ لِيَصْمُتْ."
        val sample = Hadith(
            uid = "test:separated:1",
            hadithNumber = "1",
            textAr = "$sampleIsnad $sampleMatn",
            isnadAr = sampleIsnad,
            matnAr = sampleMatn
        )
        assertTrue(sample.hasSeparateIsnadAndMatn)
        assertFalse(sample.hasMissingMatn)

        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
            vm.openHadithDetail(sample, "صحيح البخاري")
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("hadith_detail_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_isnad_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_matn_text").assertIsDisplayed()
        composeTestRule.onNodeWithText(sampleIsnad).assertIsDisplayed()
        composeTestRule.onNodeWithText(sampleMatn).assertIsDisplayed()
    }

    @Test
    fun `hadith detail screen shows missing matn warning instead of standalone isnad`() {
        val isnadOnly = "حَدَّثَنَا فُلَانٌ عَنْ فُلَانٍ عَنْ أَبِي هُرَيْرَةَ"
        val incomplete = Hadith(
            uid = "test:incomplete:1",
            hadithNumber = "99",
            textAr = isnadOnly,
            isnadAr = isnadOnly,
            matnAr = ""
        )
        assertTrue(incomplete.hasMissingMatn)

        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
            vm.openHadithDetail(incomplete, "مصنف تجريبي")
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("hadith_detail_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_isnad_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_missing_matn_notice").assertIsDisplayed()
    }
}
