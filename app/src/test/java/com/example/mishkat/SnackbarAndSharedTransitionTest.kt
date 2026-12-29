package com.example.mishkat

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.ui.MainViewModel
import com.example.mishkat.ui.MishkatSnackbarEvent
import com.example.mishkat.ui.components.SharedHadithSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SnackbarAndSharedTransitionTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `snackbar shows and auto dismisses without user interaction`() {
        val message = "تمت إزالة الحديث من المفضلة"
        composeTestRule.waitForIdle()

        composeTestRule.mainClock.autoAdvance = false
        try {
            composeTestRule.runOnUiThread {
                val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
                vm.showMessage(message)
            }
            composeTestRule.mainClock.advanceTimeBy(300L)
            composeTestRule.waitForIdle()

            // Must be visible shortly after emission
            composeTestRule.onNodeWithText(message).assertIsDisplayed()

            // Advance past SnackbarDuration.Short (4000ms) + exit animation buffer
            composeTestRule.mainClock.advanceTimeBy(4600L)
            composeTestRule.waitForIdle()

            // Must disappear automatically with zero user clicks
            composeTestRule.onAllNodesWithText(message).assertCountEquals(0)
        } finally {
            composeTestRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun `rapid consecutive snackbars replace previous message and auto dismiss`() {
        val firstMsg = "تم نسخ الحديث"
        val secondMsg = "تم حفظ الحديث في المفضلة"
        composeTestRule.waitForIdle()

        composeTestRule.mainClock.autoAdvance = false
        try {
            composeTestRule.runOnUiThread {
                val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
                vm.showMessage(firstMsg)
            }
            composeTestRule.mainClock.advanceTimeBy(250L)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText(firstMsg).assertIsDisplayed()

            // Trigger second message while the first is still displayed
            composeTestRule.runOnUiThread {
                val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
                vm.showMessage(secondMsg)
            }
            composeTestRule.mainClock.advanceTimeBy(350L)
            composeTestRule.waitForIdle()

            // First must be dismissed/replaced, second must be visible (no stacking)
            composeTestRule.onAllNodesWithText(firstMsg).assertCountEquals(0)
            composeTestRule.onNodeWithText(secondMsg).assertIsDisplayed()

            // Advance past Short duration; second must also auto-dismiss
            composeTestRule.mainClock.advanceTimeBy(4600L)
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodesWithText(secondMsg).assertCountEquals(0)
        } finally {
            composeTestRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun `snackbar manual dismiss button hides snackbar immediately`() {
        val message = "تم إنشاء الوسم"
        composeTestRule.waitForIdle()

        composeTestRule.mainClock.autoAdvance = false
        try {
            composeTestRule.runOnUiThread {
                val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
                vm.showMessage(message)
            }
            composeTestRule.mainClock.advanceTimeBy(250L)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText(message).assertIsDisplayed()

            composeTestRule.onNodeWithTag("snackbar_dismiss_btn").performClick()
            composeTestRule.mainClock.advanceTimeBy(300L)
            composeTestRule.waitForIdle()

            composeTestRule.onAllNodesWithText(message).assertCountEquals(0)
        } finally {
            composeTestRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun `snackbarEvents emits distinct ids for identical messages and does not replay`() = runTest {
        val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
        val collected = mutableListOf<MishkatSnackbarEvent>()

        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.snackbarEvents.collect { collected.add(it) }
        }

        vm.showMessage("رسالة مكررة")
        vm.showMessage("رسالة مكررة")

        assertEquals(2, collected.size)
        assertNotEquals(collected[0].id, collected[1].id)
        assertEquals("رسالة مكررة", collected[0].message)
        assertEquals("رسالة مكررة", collected[1].message)
        job.cancel()

        // New late collector must NOT receive previously emitted messages (replay == 0)
        val lateCollected = mutableListOf<MishkatSnackbarEvent>()
        val lateJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.snackbarEvents.collect { lateCollected.add(it) }
        }
        assertTrue("Expected zero replayed snackbar events", lateCollected.isEmpty())
        lateJob.cancel()
    }

    @Test
    fun `sharedSourceKey generates unique keys per source for identical hadith uid`() {
        val uid = "bukhari:1"
        val homeKey = SharedHadithSource.buildKey(SharedHadithSource.HOME_DAILY, uid)
        val searchKey = SharedHadithSource.buildKey(SharedHadithSource.SEARCH, uid)
        val favKey = SharedHadithSource.buildKey(SharedHadithSource.SAVED_FAVORITES, uid)
        val colAKey = SharedHadithSource.buildKey(SharedHadithSource.personalCollection("a"), uid)
        val colBKey = SharedHadithSource.buildKey(SharedHadithSource.personalCollection("b"), uid)

        val keys = setOf(homeKey, searchKey, favKey, colAKey, colBKey)
        assertEquals("Every source must produce a unique composite shared key", 5, keys.size)
        assertNull(SharedHadithSource.buildKey(null, uid))
        assertNull(SharedHadithSource.buildKey("", uid))
        assertNull(SharedHadithSource.buildKey(SharedHadithSource.SEARCH, ""))
    }

    @Test
    fun `swiping detail sibling preserves originHadithUid and exposes inline reading controls`() {
        val h1 = Hadith(
            uid = "shared_test:1",
            hadithNumber = "1",
            collectionId = "bukhari",
            textAr = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ",
            matnAr = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ"
        )
        val h2 = Hadith(
            uid = "shared_test:2",
            hadithNumber = "2",
            collectionId = "bukhari",
            textAr = "بُنِيَ الإِسْلامُ عَلَى خَمْسٍ",
            matnAr = "بُنِيَ الإِسْلامُ عَلَى خَمْسٍ"
        )
        val siblings = listOf(h1 to "صحيح البخاري", h2 to "صحيح البخاري")

        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
            vm.openHadithDetail(
                hadith = h1,
                collectionName = "صحيح البخاري",
                siblings = siblings,
                sharedSourceKey = SharedHadithSource.SEARCH
            )
        }
        composeTestRule.waitForIdle()

        // Verify new compact reading bar controls & inline sibling nav buttons
        composeTestRule.onNodeWithTag("detail_toggle_tashkeel_chip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_toggle_isnad_chip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("detail_inline_prev_btn").assertExists()
        composeTestRule.onNodeWithTag("detail_inline_next_btn").assertExists()

        // Switch to sibling 1 and verify originHadithUid stays locked to h1
        composeTestRule.runOnUiThread {
            val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
            vm.selectDetailSiblingIndex(1)
            val detail = vm.detailContext
            assertNotNull(detail)
            assertEquals("shared_test:2", detail!!.hadith.uniqueId)
            assertEquals("shared_test:1", detail.originHadithUid)
            assertEquals(SharedHadithSource.SEARCH, detail.sharedSourceKey)
            assertEquals("shared_test:1", vm.lastSharedHadithUid)
            assertEquals(SharedHadithSource.SEARCH, vm.lastSharedSourceKey)
        }
    }
}
