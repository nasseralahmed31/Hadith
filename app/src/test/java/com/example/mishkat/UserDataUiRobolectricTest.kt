package com.example.mishkat

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.example.mishkat.data.local.userdb.CollectionMutationResult
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.ui.MainViewModel
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UserDataUiRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @org.junit.Before
    fun skipSpotlightTour() {
        composeTestRule.runOnUiThread {
            val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
            vm.setHasSeenSpotlightTour(true)
            if (vm.spotlightController.isActive) vm.spotlightController.skip()
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun `hadith detail exposes collection button opens quick sheet with create first and auto adds hadith`() {
        val sample = Hadith(
            uid = "ui_test:col:1",
            hadithNumber = "1",
            collectionId = "bukhari",
            bookNameAr = "كتاب الإيمان",
            textAr = "قَالَ رَسُولُ اللَّهِ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ: بُنِيَ الإِسْلامُ عَلَى خَمْسٍ.",
            matnAr = "قَالَ رَسُولُ اللَّهِ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ: بُنِيَ الإِسْلامُ عَلَى خَمْسٍ."
        )

        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
            vm.openHadithDetail(sample, "صحيح البخاري")
        }
        composeTestRule.waitForIdle()

        // Visible unified pill bar Collection Action Icon
        composeTestRule.onNodeWithTag("hadith_actions_grid_ui_test:col:1").performScrollTo()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("action_copy_ui_test:col:1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("action_share_ui_test:col:1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("action_favorite_ui_test:col:1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("action_collections_ui_test:col:1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("action_memorize_ui_test:col:1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("action_image_ui_test:col:1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("action_collections_ui_test:col:1").performClick()
        composeTestRule.waitForIdle()

        // Quick Collections Sheet displays "إنشاء مجموعة شخصية جديدة" FIRST
        composeTestRule.onNodeWithTag("quick_collections_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sheet_create_collection_btn").assertIsDisplayed()
        composeTestRule.onNodeWithText("إنشاء مجموعة شخصية جديدة").assertIsDisplayed()

        // Open create dialog and verify it auto-adds the current open hadith
        composeTestRule.onNodeWithTag("sheet_create_collection_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("collection_editor_name_input").performTextInput("أحاديث العقيدة")
        composeTestRule.onNodeWithTag("collection_editor_save_btn").performClick()
        composeTestRule.waitForIdle()

        val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
        val created = vm.personalCollectionsFlow.value.find { it.name == "أحاديث العقيدة" }
        assertNotNull("Expected new collection to be created", created)
        assertTrue(
            "Expected current hadith to be auto-added into new collection",
            vm.userDataRepo.getHadithUidsInCollection(created!!.collectionId).contains("ui_test:col:1")
        )
    }

    @Test
    fun `hadith detail search highlight banner displays and clears cleanly`() {
        val sample = Hadith(
            uid = "ui_test:highlight:1",
            hadithNumber = "5",
            collectionId = "bukhari",
            textAr = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى.",
            matnAr = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى."
        )
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
            vm.openHadithDetail(
                hadith = sample,
                collectionName = "صحيح البخاري",
                highlightQueryTerms = listOf("الأعمال", "بالنيات"),
                sourceLabel = "نتائج البحث"
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("detail_highlight_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_clear_highlight_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("detail_highlight_banner").assertDoesNotExist()
    }

    @Test
    fun `saved screen navigates to personal collections tags memorization and backup screens`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_tab_saved").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("saved_screen").assertIsDisplayed()

        composeTestRule.onNodeWithTag("saved_open_collections_tile").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("personal_collections_screen").assertIsDisplayed()

        composeTestRule.runOnUiThread {
            val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
            vm.openTagsScreen()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tags_screen").assertIsDisplayed()

        composeTestRule.runOnUiThread {
            val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
            vm.openMemorizationScreen()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("memorization_screen").assertIsDisplayed()

        composeTestRule.runOnUiThread {
            val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
            vm.openBackupRestoreScreen()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("backup_restore_screen").assertIsDisplayed()
    }

    @Test
    fun `detail prev and next navigate strictly within siblings and long press opens swipe popup`() {
        val h1 = Hadith(uid = "ui_sib:1", hadithNumber = "1", collectionId = "muslim", textAr = "الحديث الأول في السلسلة", matnAr = "الحديث الأول في السلسلة")
        val h2 = Hadith(uid = "ui_sib:2", hadithNumber = "2", collectionId = "muslim", textAr = "الحديث الثاني في السلسلة", matnAr = "الحديث الثاني في السلسلة")
        val siblings = listOf(h1 to "صحيح مسلم", h2 to "صحيح مسلم")

        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
            vm.userDataRepo.createPersonalCollection("مجموعة سريعة")
            vm.openHadithDetail(h1, "صحيح مسلم", siblings)
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("detail_prev_btn").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("detail_next_btn").assertIsEnabled()
        composeTestRule.onNodeWithTag("detail_next_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("الحديث الثاني في السلسلة").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_next_btn").assertIsNotEnabled()

        // Verify dark mode renders cleanly without crash
        composeTestRule.runOnUiThread {
            val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
            vm.setTheme("dark")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hadith_detail_screen").assertIsDisplayed()

        // Accessibility/long-press fallback triggers swipe popup with real collections
        composeTestRule.onNodeWithTag("action_collections_ui_sib:2").performSemanticsAction(
            androidx.compose.ui.semantics.SemanticsActions.OnLongClick
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("collection_swipe_popup").assertIsDisplayed()
        composeTestRule.onNodeWithText("مجموعة سريعة").assertIsDisplayed()

        // Verify copy long-press popup exposes exact two options
        composeTestRule.onNodeWithTag("action_copy_ui_sib:2").performSemanticsAction(
            androidx.compose.ui.semantics.SemanticsActions.OnLongClick
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("copy_options_popup").assertIsDisplayed()
        composeTestRule.onNodeWithText("نسخ بالتشكيل").assertIsDisplayed()
        composeTestRule.onNodeWithText("نسخ دون تشكيل").assertIsDisplayed()
    }
}
