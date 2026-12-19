package com.example.mishkat

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.mishkat.data.local.WirdConfig
import com.example.mishkat.data.local.WirdReadEntry
import com.example.mishkat.data.local.WirdStorage
import com.example.mishkat.data.model.CatalogItem
import com.example.mishkat.data.search.SearchEngine
import com.example.mishkat.ui.MainViewModel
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

    @Test
    fun `multi day nawawi40 never repeats read hadiths and reports shortage without refilling`() = runBlocking {
        val engine1 = SearchEngine(context)
        val storage1 = WirdStorage(context)

        // Day 1: target 15 from nawawi40 (42 unique hadiths total)
        val day1Pick = engine1.pickWirdHadiths(
            count = 15,
            sourceMode = "collection",
            collectionId = "nawawi40",
            excludeUids = storage1.getAllReadUids(),
            seed = "2026-12-10".hashCode()
        )
        assertEquals(15, day1Pick.pickedUids.size)
        assertEquals(42, day1Pick.totalUniqueInSource)
        assertEquals(27, day1Pick.remainingUnreadAfterPick)
        day1Pick.pickedUids.forEach { uid ->
            storage1.markHadithCompleted(uid, "nawawi40", "الأربعون النووية", "2026-12-10")
        }

        // Simulate closing app / rebooting device
        val storage2 = WirdStorage(context)
        val engine2 = SearchEngine(context)

        // Day 2: must exclude all 15 from Day 1
        val day2Pick = engine2.pickWirdHadiths(
            count = 15,
            sourceMode = "collection",
            collectionId = "nawawi40",
            excludeUids = storage2.getAllReadUids(),
            seed = "2026-12-11".hashCode()
        )
        assertEquals(15, day2Pick.pickedUids.size)
        assertTrue((day1Pick.pickedUids intersect day2Pick.pickedUids.toSet()).isEmpty())
        day2Pick.pickedUids.forEach { uid ->
            storage2.markHadithCompleted(uid, "nawawi40", "الأربعون النووية", "2026-12-11")
        }

        // Day 3: only 12 unread remain; must return 12 (never refill to 15 with previously read items!)
        val day3Pick = engine2.pickWirdHadiths(
            count = 15,
            sourceMode = "collection",
            collectionId = "nawawi40",
            excludeUids = storage2.getAllReadUids(),
            seed = "2026-12-12".hashCode()
        )
        assertEquals(12, day3Pick.pickedUids.size)
        assertEquals(0, day3Pick.remainingUnreadAfterPick)
        val seenSoFar = (day1Pick.pickedUids + day2Pick.pickedUids).toSet()
        assertTrue((seenSoFar intersect day3Pick.pickedUids.toSet()).isEmpty())
        day3Pick.pickedUids.forEach { uid ->
            storage2.markHadithCompleted(uid, "nawawi40", "الأربعون النووية", "2026-12-12")
        }

        // Day 4 after another restart: 0 unread left -> returns empty, never repeats!
        val storage3 = WirdStorage(context)
        val day4Pick = engine2.pickWirdHadiths(
            count = 15,
            sourceMode = "collection",
            collectionId = "nawawi40",
            excludeUids = storage3.getAllReadUids(),
            seed = "2026-12-13".hashCode()
        )
        assertTrue(day4Pick.pickedUids.isEmpty())
        assertEquals(0, day4Pick.remainingUnreadBeforePick)
        assertEquals(42, storage3.historyFlow.value.size)
    }

    @Test
    fun `orthographic duplicates are skipped while distinct narrations across sources or chains remain independent`() {
        val engine = SearchEngine(context)
        val items = listOf(
            CatalogItem(
                uid = "bukhari:1:1:0",
                id = "b1",
                cid = "bukhari",
                cname = "صحيح البخاري",
                bkey = "1",
                num = "1",
                nar = "أبو هريرة",
                isnad = "حدثنا عبد الله عن مالك عن أبي هريرة",
                matn = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ، وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى.",
                txt = "حدثنا عبد الله عن مالك عن أبي هريرة إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ، وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى."
            ),
            // Same collection, same chain/narrator, same matn differing only in tashkeel, hamzas, and Persian Yeh/Keheh -> MUST BE DEDUPED
            CatalogItem(
                uid = "bukhari:99:1:4",
                id = "b1_dup",
                cid = "bukhari",
                cname = "صحيح البخاري",
                bkey = "99",
                num = "6001",
                nar = "ابي هريره",
                isnad = "حدثنا عبدالله عن مالک عن ابى هريرة",
                matn = "انما الاعمال بالنيات وانما لكل امرئ ما نوى",
                txt = "حدثنا عبدالله عن مالک عن ابى هريرة انما الاعمال بالنيات وانما لكل امرئ ما نوى"
            ),
            // Same matn in Muslim (different source & ID) -> independent narration, MUST BE KEPT
            CatalogItem(
                uid = "muslim:1:1:0",
                id = "m1",
                cid = "muslim",
                cname = "صحيح مسلم",
                bkey = "1",
                num = "1907",
                nar = "عمر بن الخطاب",
                isnad = "حدثنا يحيى بن يحيى عن عمر بن الخطاب",
                matn = "إنما الأعمال بالنيات وإنما لكل امرئ ما نوى",
                txt = "حدثنا يحيى بن يحيى عن عمر بن الخطاب إنما الأعمال بالنيات وإنما لكل امرئ ما نوى"
            ),
            // Same collection (bukhari) & similar matn via a DIFFERENT chain/narrator -> independent narration, MUST BE KEPT
            CatalogItem(
                uid = "bukhari:50:1:2",
                id = "b2_diff_chain",
                cid = "bukhari",
                cname = "صحيح البخاري",
                bkey = "50",
                num = "54",
                nar = "عمر بن الخطاب",
                isnad = "حدثنا الحميدي عبد الله بن الزبير عن عمر بن الخطاب",
                matn = "إنما الأعمال بالنيات وإنما لكل امرئ ما نوى",
                txt = "حدثنا الحميدي عبد الله بن الزبير عن عمر بن الخطاب إنما الأعمال بالنيات وإنما لكل امرئ ما نوى"
            )
        )

        val result = engine.pickWirdHadithsFromItems(
            items = items,
            count = 10,
            sourceMode = "all",
            seed = 10
        )
        assertEquals(3, result.totalUniqueInSource)
        assertEquals(3, result.pickedUids.size)
        assertTrue("bukhari:1:1:0" in result.pickedUids)
        assertFalse("Orthographic duplicate in same source/chain must be excluded", "bukhari:99:1:4" in result.pickedUids)
        assertTrue("Distinct source narration (Muslim) must remain independent", "muslim:1:1:0" in result.pickedUids)
        assertTrue("Distinct chain/narrator narration must remain independent", "bukhari:50:1:2" in result.pickedUids)

        // If the canonical Bukhari entry is later excluded as already read, its orthographic twin must ALSO stay excluded!
        val afterReadingOne = engine.pickWirdHadithsFromItems(
            items = items,
            count = 10,
            sourceMode = "collection",
            collectionId = "bukhari",
            excludeUids = setOf("bukhari:1:1:0"),
            seed = 11
        )
        assertEquals(listOf("bukhari:50:1:2"), afterReadingOne.pickedUids)
    }

    @Test
    fun `book source mode picks hadiths strictly in sequential book order without repetition`() = runBlocking {
        val engine = SearchEngine(context)
        val books = engine.getBooksForCollection("bukhari")
        // Pick a book that has multiple pages / > 6 hadiths (e.g. "2" = Kitab al-Iman)
        val targetBook = books.firstOrNull { it.first == "2" }?.first ?: books.first().first

        val batch1 = engine.pickWirdHadiths(
            count = 4,
            sourceMode = "book",
            collectionId = "bukhari",
            bookKey = targetBook
        )
        assertEquals(4, batch1.pickedUids.size)

        val batch2 = engine.pickWirdHadiths(
            count = 4,
            sourceMode = "book",
            collectionId = "bukhari",
            bookKey = targetBook,
            excludeUids = batch1.pickedUids.toSet()
        )
        assertTrue(batch2.pickedUids.isNotEmpty())
        assertTrue((batch1.pickedUids intersect batch2.pickedUids.toSet()).isEmpty())

        val combinedItems = engine.getHadithsByUids(batch1.pickedUids + batch2.pickedUids)
        val numbers = combinedItems.mapNotNull { it.first.displayNumber?.toIntOrNull() }
        assertTrue("Expected book numbers in non-decreasing sequential order: $numbers", numbers == numbers.sorted())
    }

    @Test
    fun `viewModel handles mid day target growth source switch and restart without duplicate hadiths`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm1 = MainViewModel(app)

        vm1.wirdStorage.updateConfig(
            WirdConfig(
                dailyTarget = 5,
                sourceMode = "collection",
                sourceCollectionId = "nawawi40",
                sourceCollectionName = "الأربعون النووية"
            )
        )
        vm1.ensureTodayWirdLoaded()
        assertEquals(5, vm1.wirdHadiths.size)
        assertNull(vm1.wirdShortageNotice)
        val initialUids = vm1.wirdHadiths.map { it.first.uniqueId }
        assertEquals(5, initialUids.toSet().size)

        // Mark first two read
        vm1.wirdGoToIndex(0)
        vm1.markCurrentWirdHadithRead()
        vm1.markCurrentWirdHadithRead()
        assertEquals(2, vm1.wirdSessionFlow.value.completedUids.size)

        // Mid-day target increase 5 -> 12: original 5 preserved, 7 distinct new items appended
        vm1.wirdStorage.updateConfig(vm1.wirdConfigFlow.value.copy(dailyTarget = 12))
        vm1.ensureTodayWirdLoaded()
        assertEquals(12, vm1.wirdHadiths.size)
        val expandedUids = vm1.wirdHadiths.map { it.first.uniqueId }
        assertEquals(12, expandedUids.toSet().size)
        assertTrue(initialUids.all { it in expandedUids })

        // Switch source same day to qudsi40 and back to nawawi40 -> today's read UIDs never repeat & sessions don't leak
        vm1.wirdStorage.updateConfig(
            WirdConfig(
                dailyTarget = 5,
                sourceMode = "collection",
                sourceCollectionId = "qudsi40",
                sourceCollectionName = "الأربعون القدسية"
            )
        )
        vm1.ensureTodayWirdLoaded(forceRefreshSource = true)
        assertTrue(vm1.wirdHadiths.all { it.first.collectionId == "qudsi40" })
        assertTrue(vm1.wirdSessionFlow.value.completedUids.isEmpty())

        val readBeforeSwitch = vm1.wirdStorage.getAllReadUids()
        vm1.wirdStorage.updateConfig(
            WirdConfig(
                dailyTarget = 50, // larger than 42 total in nawawi40 (with 2 already read today -> 40 remain)
                sourceMode = "collection",
                sourceCollectionId = "nawawi40",
                sourceCollectionName = "الأربعون النووية"
            )
        )
        vm1.ensureTodayWirdLoaded(forceRefreshSource = true)
        val remainingUids = vm1.wirdHadiths.map { it.first.uniqueId }
        assertEquals(40, remainingUids.size)
        assertEquals(40, remainingUids.toSet().size)
        assertTrue((readBeforeSwitch intersect remainingUids.toSet()).isEmpty())
        assertNotNull("Expected shortage message when fewer non-duplicate hadiths remain", vm1.wirdShortageNotice)

        // Simulate app restart / reboot and verify queue + history persisted cleanly
        val vmAfterRestart = MainViewModel(app)
        vmAfterRestart.ensureTodayWirdLoaded()
        assertEquals(remainingUids, vmAfterRestart.wirdHadiths.map { it.first.uniqueId })
        assertEquals(readBeforeSwitch, vmAfterRestart.wirdStorage.getAllReadUids())
    }
}
