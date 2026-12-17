package com.example.mishkat

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

    @Test
    fun `hadith detail displays word tap hint and renders word meaning bottom sheet`() {
        val sampleMatn = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ"
        val sample = Hadith(
            uid = "test:word_sheet:1",
            hadithNumber = "1",
            textAr = sampleMatn,
            isnadAr = "عن عمر بن الخطاب رضي الله عنه",
            matnAr = sampleMatn
        )
        val cached = com.example.mishkat.data.ai.WordMeaningExplanation(
            hadithUid = sample.uniqueId,
            word = "بِالنِّيَّاتِ",
            normalizedWord = "بالنيات",
            vocalizedWord = "النِّيَّات",
            root = "ن و ي",
            partOfSpeech = "جمع مؤنث سالم",
            lexicalMeaning = "العزم والقصد القلبي",
            contextualMeaning = "المقصود به قصد القلب وعزمه على طاعة الله",
            scholarlyNote = "الباء تفيد المصاحبة",
            relatedTerms = listOf("الإخلاص", "القصد")
        )

        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
            vm.extendedStorage.saveWordMeaning(cached)
            vm.openHadithDetail(sample, "صحيح البخاري")
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("detail_word_tap_hint").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cached_word_chip_بالنيات")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
        assertTrue("WordMeaningBottomSheet must open when word chip is tapped", vm.wordMeaningSheetVisible)
        composeTestRule.onNodeWithTag("word_meaning_bottom_sheet").assertExists()
        composeTestRule.onNodeWithTag("word_meaning_word_title").assertExists()
        composeTestRule.onNodeWithText("المقصود به قصد القلب وعزمه على طاعة الله").assertExists()
        composeTestRule.onNodeWithTag("word_meaning_close_btn").performClick()
        composeTestRule.waitForIdle()
        assertFalse("WordMeaningBottomSheet must close when close button is tapped", vm.wordMeaningSheetVisible)
    }
}
