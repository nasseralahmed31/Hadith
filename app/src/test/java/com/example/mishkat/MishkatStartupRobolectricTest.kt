package com.example.mishkat

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.example.mishkat.data.local.ExtendedStorage
import com.example.mishkat.data.local.WirdStorage
import com.example.mishkat.data.local.userdb.MishkatUserDatabase
import com.example.mishkat.data.local.userdb.UserDataRepository
import com.example.mishkat.data.repository.HadithRepository
import com.example.mishkat.data.search.SearchEngine
import com.example.mishkat.ui.MainViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MishkatStartupRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun resetSearchCaches() {
        SearchEngine.resetAllCachesForTests()
    }

    @Test
    fun `cold launch displays home without loading 137MB catalog into memory`() {
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(1000)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_search_bar").assertIsDisplayed()

        val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
        // Wait briefly for IO coroutines in init{} to complete if needed
        val deadline = System.currentTimeMillis() + 5_000L
        while ((vm.dailyHadith == null || vm.randomHadith == null || vm.manifest == null) &&
            System.currentTimeMillis() < deadline
        ) {
            Thread.sleep(50)
            composeTestRule.waitForIdle()
        }

        assertNotNull("Manifest should load at startup", vm.manifest)
        assertNotNull("Daily hadith should load at startup", vm.dailyHadith)
        assertNotNull("Random hadith should load at startup", vm.randomHadith)
        assertFalse(
            "Startup MUST NOT decompress or retain catalog.json in memory",
            vm.searchEngine.isCatalogLoaded
        )
    }

    @Test
    fun `deterministic daily hadith and UID lookup work in O1 without loading catalog`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = HadithRepository(context)
        val engine = SearchEngine(context)
        SearchEngine.resetAllCachesForTests()

        val firstDaily = engine.getDailyHadith(repo)
        val secondDaily = engine.getDailyHadith(repo)
        assertEquals(firstDaily.first.uniqueId, secondDaily.first.uniqueId)
        assertTrue(firstDaily.first.fullText.isNotBlank())
        assertTrue(firstDaily.second.isNotBlank())
        assertFalse("getDailyHadith must not load full catalog", engine.isCatalogLoaded)

        val direct = engine.getHadithByUid("bukhari:1:0001:0", repo)
        assertNotNull(direct)
        assertEquals("bukhari:1:0001:0", direct!!.first.uniqueId)
        assertEquals("صحيح البخاري", direct.second)
        assertFalse("Standard UID lookup must not load full catalog", engine.isCatalogLoaded)
    }

    @Test
    fun `partial legacy user JSON from older app versions sanitizes safely without NPE or 0sp crash`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        MishkatUserDatabase.resetForTests()
        app.deleteDatabase(MishkatUserDatabase.DATABASE_NAME)

        // Simulate partial/upgraded JSON files missing newer fields (so Gson yields null lists/strings and 0f floats)
        File(app.filesDir, "app_preferences_v2.json").writeText(
            """{"notificationsEnabled":true,"lastRandomHadithUid":"bukhari:1:0001:0"}"""
        )
        File(app.filesDir, "reading_plan_stats.json").writeText(
            """{"streakDays":3}"""
        )
        File(app.filesDir, "wird_config.json").writeText(
            """{"dailyTarget":0}"""
        )
        File(app.filesDir, "wird_history.json").writeText(
            """[{"hadithUid":"bukhari:1:0001:0","dateKey":"2026-01-01"},{}]"""
        )

        val userRepo = UserDataRepository(app)
        val extended = ExtendedStorage(userRepo)
        val prefs = extended.prefsFlow.value
        assertEquals("system", prefs.themeMode)
        assertEquals("cairo", prefs.readingFontFamily)
        assertTrue("readingFontSize must default > 0f", prefs.readingFontSize >= 14f)
        assertTrue("readingLineSpacing must default > 0f", prefs.readingLineSpacing >= 1.45f)
        assertTrue("dailyGoalTarget must default >= 1", prefs.dailyGoalTarget >= 1)
        assertNotNull(prefs.favoriteTopicIds)
        assertNotNull(prefs.recentSearches)

        val plan = extended.readingPlanFlow.value
        assertNotNull(plan.todayReadUids)
        assertNotNull(plan.collectionReadUids)
        assertEquals(0, plan.effectiveTodayCount("2026-12-25"))

        val wirdStorage = WirdStorage(app)
        assertEquals("all", wirdStorage.configFlow.value.sourceMode)
        assertEquals(1, wirdStorage.configFlow.value.dailyTarget)
        assertEquals(1, wirdStorage.historyFlow.value.size)

        // Verify ViewModel initializes cleanly with saved lastRandomHadithUid and sanitized data without loading catalog
        SearchEngine.resetAllCachesForTests()
        val vm = MainViewModel(app)
        val deadline = System.currentTimeMillis() + 5_000L
        while ((vm.dailyHadith == null || vm.randomHadith == null) && System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(25)
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertEquals("bukhari:1:0001:0", vm.randomHadith?.first?.uniqueId)
        assertFalse(vm.searchEngine.isCatalogLoaded)

        // Clean up isolated DB and test files
        File(app.filesDir, "app_preferences_v2.json").delete()
        File(app.filesDir, "reading_plan_stats.json").delete()
        File(app.filesDir, "wird_config.json").delete()
        File(app.filesDir, "wird_history.json").delete()
        MishkatUserDatabase.resetForTests()
    }

    @Test
    fun `legacy list JSON files with null elements or missing fields migrate safely without crash`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        MishkatUserDatabase.resetForTests()
        app.deleteDatabase(MishkatUserDatabase.DATABASE_NAME)

        val files = listOf(
            "saved_hadiths.json" to """[null,{"id":"bukhari:1:0001:0"},{}]""",
            "bookmarks.json" to """[null,{"id":"bukhari:1:0001:0","label":null},{"collectionName":"test"}]""",
            "hadith_notes.json" to """[null,{"hadithId":"bukhari:1:0001:0","note":"ملاحظة"},{"hadithId":"bukhari:1:0002:0","note":null}]""",
            "reading_history.json" to """[null,{"id":"bukhari:1:0001:0"}]""",
            "reading_progress.json" to """[null,{"collectionId":"bukhari","pageIndex":2}]""",
            "notification_schedules.json" to """[null,{"id":"sched_1","hour":8,"minute":30,"enabled":true},{}]"""
        )
        files.forEach { (name, content) -> File(app.filesDir, name).writeText(content) }

        try {
            val userRepo = UserDataRepository(app)
            assertEquals(1, userRepo.favoritesFlow.value.size)
            assertEquals("bukhari:1:0001:0", userRepo.favoritesFlow.value.first().id)
            assertEquals(1, userRepo.bookmarksFlow.value.size)
            assertEquals("", userRepo.bookmarksFlow.value.first().label)
            assertEquals(1, userRepo.notesFlow.value.size)
            assertEquals(1, userRepo.historyFlow.value.size)
            assertEquals(1, userRepo.progressFlow.value.size)
            assertEquals(1, userRepo.scheduleFlow.value.size)
            assertEquals("08:30", userRepo.scheduleFlow.value.first().timeStr)
            assertEquals("random", userRepo.scheduleFlow.value.first().mode)
        } finally {
            files.forEach { (name, _) -> File(app.filesDir, name).delete() }
            MishkatUserDatabase.resetForTests()
            app.deleteDatabase(MishkatUserDatabase.DATABASE_NAME)
        }
    }

    @Test
    fun `type-mismatched or corrupt records are skipped without discarding valid records in same file`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        MishkatUserDatabase.resetForTests()
        app.deleteDatabase(MishkatUserDatabase.DATABASE_NAME)

        val files = listOf(
            // One invalid object with wrong primitive type ("savedAt": "not_a_number") + a primitive 123 + one valid record
            "saved_hadiths.json" to """[{"id":"bad:1","savedAt":"not_a_number"},123,{"id":"bukhari:1:0001:0","collectionName":"صحيح البخاري","savedAt":1700000000}]""",
            // Truncated/invalid JSON should not crash or break other files
            "bookmarks.json" to """[{"id":"broken""",
            // Empty file
            "hadith_notes.json" to "",
            // Wrong type in one record alongside valid record
            "reading_progress.json" to """[{"collectionId":"bad","pageIndex":"nan"},{"collectionId":"muslim","collectionName":"صحيح مسلم","bookKey":"1","bookName":"الإيمان","pageIndex":3,"updatedAt":500}]""",
            // Invalid schedule alongside valid schedule with out-of-range hour
            "notification_schedules.json" to """[{"id":"bad","hour":"eight"},{"id":"ok_1","hour":99,"minute":15,"enabled":true}]"""
        )
        files.forEach { (name, content) -> File(app.filesDir, name).writeText(content) }

        try {
            val userRepo = UserDataRepository(app)
            assertEquals(1, userRepo.favoritesFlow.value.size)
            assertEquals("bukhari:1:0001:0", userRepo.favoritesFlow.value.first().id)
            assertEquals(0, userRepo.bookmarksFlow.value.size)
            assertEquals(0, userRepo.notesFlow.value.size)
            assertEquals(1, userRepo.progressFlow.value.size)
            assertEquals("muslim", userRepo.progressFlow.value.first().collectionId)
            assertEquals(1, userRepo.scheduleFlow.value.size)
            assertEquals(23, userRepo.scheduleFlow.value.first().hour)
            assertEquals("23:15", userRepo.scheduleFlow.value.first().timeStr)
        } finally {
            files.forEach { (name, _) -> File(app.filesDir, name).delete() }
            MishkatUserDatabase.resetForTests()
            app.deleteDatabase(MishkatUserDatabase.DATABASE_NAME)
        }
    }

    @Test
    fun `user data survives database reinitialization and startup recovers from invalid saved random UID`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        MishkatUserDatabase.resetForTests()
        app.deleteDatabase(MishkatUserDatabase.DATABASE_NAME)

        File(app.filesDir, "app_preferences_v2.json").writeText(
            """{"lastRandomHadithUid":"corrupt:999:9999:99"}"""
        )

        try {
            val firstRepo = UserDataRepository(app)
            val ext = ExtendedStorage(firstRepo)
            ext.saveNote("bukhari:1:0001:0", "فائدة مهمة")
            val tagRes = firstRepo.createTag("وسم اختباري")
            assertTrue(tagRes is com.example.mishkat.data.local.userdb.TagMutationResult.Success)
            val tagId = (tagRes as com.example.mishkat.data.local.userdb.TagMutationResult.Success).tag.tagId
            assertTrue(firstRepo.attachTagToHadith("bukhari:1:0001:0", tagId))

            // Simulate app restart
            MishkatUserDatabase.resetForTests()
            val reopenedRepo = UserDataRepository(app)
            assertEquals("فائدة مهمة", reopenedRepo.notesFlow.value.firstOrNull { it.hadithId == "bukhari:1:0001:0" }?.note)
            assertTrue(reopenedRepo.hadithTagsMapFlow.value["bukhari:1:0001:0"]?.contains(tagId) == true)

            // Simulate startup recovery with bogus lastRandomHadithUid
            SearchEngine.resetAllCachesForTests()
            val vm = MainViewModel(app)
            val deadline = System.currentTimeMillis() + 5_000L
            while ((vm.dailyHadith == null || vm.randomHadith == null || vm.manifest == null) &&
                System.currentTimeMillis() < deadline
            ) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                Thread.sleep(25)
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            assertNotNull("Startup must recover with a random hadith", vm.randomHadith)
            assertTrue(vm.randomHadith!!.first.fullText.isNotBlank())
        } finally {
            File(app.filesDir, "app_preferences_v2.json").delete()
            MishkatUserDatabase.resetForTests()
            app.deleteDatabase(MishkatUserDatabase.DATABASE_NAME)
        }
    }
}
