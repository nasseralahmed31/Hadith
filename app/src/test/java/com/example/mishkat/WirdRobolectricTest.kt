package com.example.mishkat

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.mishkat.data.local.WirdConfig
import com.example.mishkat.data.local.WirdReadEntry
import com.example.mishkat.data.local.WirdStorage
import com.example.mishkat.data.search.SearchEngine
import com.example.mishkat.util.NotificationHelper
import com.example.mishkat.util.WirdReminderWorker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WirdRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext<Context>()
        listOf("wird_config.json", "wird_session.json", "wird_history.json").forEach {
            File(context.filesDir, it).delete()
        }
    }

    @Test
    fun `viewing queue does not count as read and duplicate confirmations are prevented`() {
        val storage = WirdStorage(context)
        val today = storage.todayDateKey()

        storage.updateConfig(WirdConfig(dailyTarget = 3))
        storage.saveSessionQueue(
            dateKey = today,
            targetCount = 3,
            sourceSignature = "all",
            queueUids = listOf("h1", "h2", "h3")
        )

        // Mere queue load / viewing must NOT increment completed count
        assertEquals(0, storage.sessionFlow.value.completedCountFor(today))
        assertEquals(3, storage.sessionFlow.value.remainingCountFor(today, 3))
        assertFalse(storage.isGoalCompletedToday(today))

        // Confirm h1 once
        val first = storage.markHadithCompleted("h1", "bukhari", "صحيح البخاري", today)
        assertTrue(first.added)
        assertFalse(first.justReachedGoal)
        assertEquals(1, first.completedCount)

        // Confirm h1 again same day -> must NOT duplicate-count
        val dup = storage.markHadithCompleted("h1", "bukhari", "صحيح البخاري", today)
        assertFalse(dup.added)
        assertEquals(1, dup.completedCount)
        assertEquals(1, storage.historyFlow.value.size)

        // Confirm h2 and h3 -> reaches goal on h3
        val second = storage.markHadithCompleted("h2", "bukhari", "صحيح البخاري", today)
        assertTrue(second.added)
        assertFalse(second.justReachedGoal)
        val third = storage.markHadithCompleted("h3", "muslim", "صحيح مسلم", today)
        assertTrue(third.added)
        assertTrue(third.justReachedGoal)
        assertTrue(storage.isGoalCompletedToday(today))
    }

    @Test
    fun `reading position and config persist across storage restarts`() {
        val storage = WirdStorage(context)
        val today = storage.todayDateKey()

        storage.updateConfig(
            WirdConfig(
                dailyTarget = 10,
                sourceMode = "collection",
                sourceCollectionId = "bukhari",
                sourceCollectionName = "صحيح البخاري",
                reminderEnabled = true,
                reminderHour = 7,
                reminderMinute = 45
            )
        )
        storage.saveSessionQueue(
            dateKey = today,
            targetCount = 10,
            sourceSignature = "collection:bukhari",
            queueUids = (1..10).map { "b:$it" }
        )
        storage.saveCurrentIndex(4, today)
        storage.markHadithCompleted("b:1", "bukhari", "صحيح البخاري", today)
        storage.markHadithCompleted("b:2", "bukhari", "صحيح البخاري", today)

        // Simulate full app restart / reboot by creating a fresh WirdStorage instance
        val reloaded = WirdStorage(context)
        assertEquals(10, reloaded.configFlow.value.dailyTarget)
        assertEquals("bukhari", reloaded.configFlow.value.sourceCollectionId)
        assertTrue(reloaded.configFlow.value.reminderEnabled)
        assertEquals(7, reloaded.configFlow.value.reminderHour)
        assertEquals(45, reloaded.configFlow.value.reminderMinute)
        assertEquals(4, reloaded.sessionFlow.value.currentIndex)
        assertEquals(2, reloaded.sessionFlow.value.completedCountFor(today))
        assertEquals(8, reloaded.sessionFlow.value.remainingCountFor(today, 10))
    }

    @Test
    fun `changing daily target mid day updates remaining and goal completion status`() {
        val storage = WirdStorage(context)
        val today = storage.todayDateKey()

        storage.updateConfig(WirdConfig(dailyTarget = 5))
        storage.markHadithCompleted("u1", "bukhari", "صحيح البخاري", today)
        storage.markHadithCompleted("u2", "bukhari", "صحيح البخاري", today)
        assertFalse(storage.isGoalCompletedToday(today))

        // Lower target to 2 -> goal is now met
        storage.updateConfig(WirdConfig(dailyTarget = 2))
        assertTrue(storage.isGoalCompletedToday(today))
        assertEquals(0, storage.sessionFlow.value.remainingCountFor(today, 2))

        // Raise target to 15 -> remaining becomes 13
        storage.updateConfig(WirdConfig(dailyTarget = 15))
        assertFalse(storage.isGoalCompletedToday(today))
        assertEquals(13, storage.sessionFlow.value.remainingCountFor(today, 15))
    }

    @Test
    fun `statistics calculate total week month average streak and calendar accurately`() {
        val storage = WirdStorage(context)
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        val today = fmt.format(Calendar.getInstance().time)
        val yesterday = fmt.format(Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }.time)
        val twoDaysAgo = fmt.format(Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -2) }.time)
        val tenDaysAgo = fmt.format(Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -10) }.time)

        storage.updateConfig(WirdConfig(dailyTarget = 2))

        // Today: 2 (goal met), Yesterday: 2 (goal met), Two days ago: 1 (partial), Ten days ago: 2 (goal met)
        storage.mergeExternalEntries(
            listOf(
                WirdReadEntry("a1", "bukhari", "صحيح البخاري", today, 1L),
                WirdReadEntry("a2", "bukhari", "صحيح البخاري", today, 2L),
                WirdReadEntry("a2", "bukhari", "صحيح البخاري", today, 3L), // duplicate must be ignored
                WirdReadEntry("b1", "muslim", "صحيح مسلم", yesterday, 4L),
                WirdReadEntry("b2", "muslim", "صحيح مسلم", yesterday, 5L),
                WirdReadEntry("c1", "malik", "موطأ مالك", twoDaysAgo, 6L),
                WirdReadEntry("d1", "nawawi40", "الأربعون النووية", tenDaysAgo, 7L),
                WirdReadEntry("d2", "nawawi40", "الأربعون النووية", tenDaysAgo, 8L)
            )
        )

        val stats = storage.computeStats(today)
        assertEquals(7, stats.totalRead)
        assertEquals(2, stats.todayRead)
        assertEquals(5, stats.weekRead)
        assertEquals(7, stats.monthRead)
        assertEquals(2, stats.currentStreak) // today + yesterday
        assertEquals(2, stats.longestStreak)
        assertEquals(7f / 4f, stats.dailyAverage, 0.01f)
        assertTrue(today in stats.completedDateKeys)
        assertTrue(yesterday in stats.completedDateKeys)
        assertFalse(twoDaysAgo in stats.completedDateKeys)
        assertTrue(tenDaysAgo in stats.completedDateKeys)
    }

    @Test
    fun `reminder skips when goal completed or notifications disabled and posts safely with permission`() {
        assertFalse(WirdReminderWorker.shouldSendReminder(wirdReminderEnabled = false, appNotificationsEnabled = true, goalCompletedToday = false))
        assertFalse(WirdReminderWorker.shouldSendReminder(wirdReminderEnabled = true, appNotificationsEnabled = false, goalCompletedToday = false))
        assertFalse(WirdReminderWorker.shouldSendReminder(wirdReminderEnabled = true, appNotificationsEnabled = true, goalCompletedToday = true))
        assertTrue(WirdReminderWorker.shouldSendReminder(wirdReminderEnabled = true, appNotificationsEnabled = true, goalCompletedToday = false))

        val app = ApplicationProvider.getApplicationContext<Application>()
        assertFalse(NotificationHelper.showWirdReminderNotification(app))

        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(NotificationHelper.showWirdReminderNotification(app))
    }

    @Test
    fun `catalog queue picker pulls distinct offline hadiths for all collection and book modes`() = runBlocking {
        val engine = SearchEngine(context)

        val allQueue = engine.pickWirdHadithUids(count = 10, sourceMode = "all", seed = 42)
        assertEquals(10, allQueue.size)
        assertEquals(10, allQueue.toSet().size)

        val bukhariQueue = engine.pickWirdHadithUids(
            count = 5,
            sourceMode = "collection",
            collectionId = "bukhari",
            seed = 7
        )
        assertEquals(5, bukhariQueue.size)
        val bukhariHadiths = engine.getHadithsByUids(bukhariQueue)
        assertTrue(bukhariHadiths.all { it.first.collectionId == "bukhari" })

        val books = engine.getBooksForCollection("bukhari")
        assertTrue("Expected books list for Sahih al-Bukhari", books.isNotEmpty())
        val firstBookKey = books.first().first
        val bookQueue = engine.pickWirdHadithUids(
            count = 5,
            sourceMode = "book",
            collectionId = "bukhari",
            bookKey = firstBookKey,
            seed = 1
        )
        assertTrue(bookQueue.isNotEmpty())
        val loaded = engine.getHadithsByUids(bookQueue)
        assertEquals(bookQueue.size, loaded.size)
    }
}
