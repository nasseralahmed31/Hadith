package com.example.mishkat

import android.content.Intent
import android.provider.MediaStore
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.ui.MainViewModel
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class HadithImagePreviewUiTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun registerMediaProvider() {
        Robolectric.setupContentProvider(TestMediaProvider::class.java, MediaStore.AUTHORITY)
        composeTestRule.runOnUiThread {
            val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
            vm.setHasSeenSpotlightTour(true)
            if (vm.spotlightController.isActive) vm.spotlightController.skip()
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun `hadith image preview customizes styles saves png to gallery and fires image share intent`() {
        composeTestRule.waitForIdle()
        val activity = composeTestRule.activity
        val vm = ViewModelProvider(activity)[MainViewModel::class.java]

        val testHadith = Hadith(
            id = "42",
            textAr = "عَنْ أَبِي هُرَيْرَةَ قَالَ: قَالَ رَسُولُ اللَّهِ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ: «مَنْ سَلَكَ طَرِيقًا يَلْتَمِسُ فِيهِ عِلْمًا، سَهَّلَ اللَّهُ لَهُ بِهِ طَرِيقًا إِلَى الْجَنَّةِ».",
            hadithNumber = "2699",
            collectionId = "muslim",
            bookNameAr = "كتاب الذكر والدعاء والتوبة والاستغفار",
            narrator = "أبو هريرة",
            gradeAr = "صحيح",
            matnAr = "مَنْ سَلَكَ طَرِيقًا يَلْتَمِسُ فِيهِ عِلْمًا، سَهَّلَ اللَّهُ لَهُ بِهِ طَرِيقًا إِلَى الْجَنَّةِ"
        )

        composeTestRule.runOnUiThread {
            vm.openCardDialog(testHadith, "صحيح مسلم")
        }
        composeTestRule.waitForIdle()

        // Verify preview modal & live card elements
        composeTestRule.onNodeWithTag("hadith_image_preview_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hadith_image_preview_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("عن أبو هريرة").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("صحيح مسلم • حديث 2699").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("صحيح").performScrollTo().assertIsDisplayed()

        // Switch background template (light CLASSIC), alignment (RIGHT), ornament (GEOMETRIC), text color (EMERALD)
        composeTestRule.onNodeWithTag("card_template_classic").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("فاتحة").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("image_ornament_geometric").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("image_align_right").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("image_text_color_emerald").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Save PNG image to gallery
        composeTestRule.onNodeWithTag("save_hadith_image_btn").assertIsDisplayed().performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            runCatching {
                composeTestRule.onNodeWithTag("image_export_status_banner").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onAllNodes(androidx.compose.ui.test.hasText("تم حفظ الصورة في المعرض بنجاح")).fetchSemanticsNodes().let { nodes ->
            assertTrue("Expected at least one confirmation message node", nodes.isNotEmpty())
        }

        // Trigger Share Image directly
        composeTestRule.onNodeWithTag("share_hadith_image_btn").assertIsDisplayed().performClick()
        val shadowActivity = Shadows.shadowOf(activity)
        var startedChooser: Intent? = null
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            startedChooser = shadowActivity.nextStartedActivity
            startedChooser != null
        }
        assertNotNull("Expected share image chooser intent to start", startedChooser)
        assertEquals(Intent.ACTION_CHOOSER, startedChooser!!.action)
        @Suppress("DEPRECATION")
        val sendIntent = startedChooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(sendIntent)
        assertEquals(Intent.ACTION_SEND, sendIntent!!.action)
        assertEquals("image/png", sendIntent.type)
    }

    @Test
    fun `opening and closing hadith detail preserves search query results and tab state`() {
        composeTestRule.waitForIdle()
        val activity = composeTestRule.activity
        val vm = ViewModelProvider(activity)[MainViewModel::class.java]

        val sampleHadith = Hadith(
            id = "101",
            textAr = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ",
            hadithNumber = "1",
            collectionId = "bukhari",
            bookNameAr = "بدء الوحي",
            narrator = "عمر بن الخطاب",
            gradeAr = "صحيح"
        )

        composeTestRule.runOnUiThread {
            vm.navigateToTab("search")
            vm.searchQuery = "الأعمال"
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("search_input").assertIsDisplayed()

        composeTestRule.runOnUiThread {
            vm.openHadithDetail(sampleHadith, "صحيح البخاري")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hadith_detail_screen").assertIsDisplayed()

        composeTestRule.onNodeWithTag("detail_back_btn").performClick()
        composeTestRule.waitForIdle()

        assertEquals("search", vm.currentTab)
        assertEquals("الأعمال", vm.searchQuery)
        composeTestRule.onNodeWithTag("search_input").assertIsDisplayed()
    }
}
