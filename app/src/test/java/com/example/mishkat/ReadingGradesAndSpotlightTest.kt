package com.example.mishkat

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.mishkat.data.grades.EncyclopediaGradeStats
import com.example.mishkat.data.grades.HadithGradeCategory
import com.example.mishkat.data.grades.HadithGradeEntry
import com.example.mishkat.data.grades.HadithGradeFilters
import com.example.mishkat.data.grades.HadithGradesRepository
import com.example.mishkat.data.local.ExtendedStorage
import com.example.mishkat.data.local.ReadingPlanStats
import com.example.mishkat.data.local.userdb.*
import com.example.mishkat.ui.components.spotlight.MishkatSpotlightSteps
import com.example.mishkat.ui.components.spotlight.SpotlightKeys
import com.example.mishkat.ui.components.spotlight.SpotlightScreen
import com.example.mishkat.ui.components.spotlight.SpotlightTourController
import com.example.mishkat.util.HadithCopyHelper
import com.google.gson.Gson
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.mishkat.ui.components.spotlight.SpotlightTourOverlay
import com.example.mishkat.ui.theme.MishkatTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class ReadingGradesAndSpotlightTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MishkatUserDatabase.resetForTests()
        context.deleteDatabase(MishkatUserDatabase.DATABASE_NAME)
    }

    @Test
    fun `defensive clamping never exceeds total count or 100 percent`() {
        val qudsiOverflow = computeClampedProgress(actualReadCount = 54, totalCount = 40)
        assertEquals(40, qudsiOverflow.safeReadCount)
        assertEquals(40, qudsiOverflow.totalCount)
        assertEquals(100, qudsiOverflow.percentage)

        val negative = computeClampedProgress(actualReadCount = -5, totalCount = 40)
        assertEquals(0, negative.safeReadCount)
        assertEquals(0, negative.percentage)

        val emptyScope = computeClampedProgress(actualReadCount = 12, totalCount = 0)
        assertEquals(0, emptyScope.safeReadCount)
        assertEquals(0, emptyScope.totalCount)
        assertEquals(0, emptyScope.percentage)
    }

    @Test
    fun `strict scope intersection ignores out-of-scope and stale read ids`() {
        val validQudsi = setOf("q1", "q2", "q3", "q4")
        val userReads = setOf("q1", "q3", "other_book_1", "other_book_2", "stale_deleted_id")

        val progress = computeScopedReadProgress(
            userReadUids = userReads,
            validScopeHadithIds = validQudsi
        )
        assertEquals(2, progress.safeReadCount)
        assertEquals(4, progress.totalCount)
        assertEquals(50, progress.percentage)
    }

    @Test
    fun `recordHadithRead strictly deduplicates repeated reads`() {
        val db = MishkatUserDatabase.getInstance(context)
        val repo = UserDataRepository(db)
        val storage = ExtendedStorage(repo)

        storage.recordHadithRead("bukhari:1", "bukhari")
        storage.recordHadithRead("bukhari:1", "bukhari")
        storage.recordHadithRead("bukhari:1", "bukhari")
        storage.recordHadithRead("bukhari:2", "bukhari")

        val stats = repo.readingPlanFlow.value
        assertEquals(listOf("bukhari:1", "bukhari:2"), stats.todayReadUids.sorted())
        assertEquals(2, stats.collectionReadUids["bukhari"]?.distinct()?.size)
        assertEquals(2, stats.totalReadCount)
    }

    @Test
    fun `startup sanitization removes stale uids and deduplicates legacy plan stats once`() {
        val dbHelper = MishkatUserDatabase.getInstance(context)
        val repo = UserDataRepository(dbHelper)
        val sql = dbHelper.writableDatabase

        // Insert valid + stale read_states
        listOf("h1", "h2", "stale_99").forEach { uid ->
            val cv = ContentValues().apply {
                put("hadith_uid", uid)
                put("first_read_at", 100L)
                put("last_read_at", 100L)
                put("read_count", 1)
                put("collection_id", "col1")
            }
            sql.insertWithOnConflict("read_states", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }

        // Insert legacy ReadingPlanStats JSON with duplicates and stale IDs
        val dirtyPlan = ReadingPlanStats(
            streakDays = 3,
            lastActiveDate = "2027-01-01",
            todayDate = "2027-01-01",
            todayReadUids = listOf("h1", "h1", "stale_99"),
            totalReadCount = 99,
            collectionReadUids = mapOf("col1" to listOf("h1", "h1", "h2", "h3", "stale_99"))
        )
        val prefCv = ContentValues().apply {
            put("pref_key", MishkatUserDatabase.PREF_KEY_READING_PLAN_JSON)
            put("pref_value", Gson().toJson(dirtyPlan))
        }
        sql.insertWithOnConflict("app_preferences", null, prefCv, SQLiteDatabase.CONFLICT_REPLACE)

        val validUids = setOf("h1", "h2", "h3", "h4")
        val removedFirst = repo.sanitizeReadStatesAgainstValidUids(validUids, catalogSignature = "sig_v1")
        assertEquals(1, removedFirst)
        assertEquals(setOf("h1", "h2", "h3"), repo.readStatesFlow.value.keys)
        assertEquals(listOf("h1", "h2", "h3"), repo.readingPlanFlow.value.collectionReadUids["col1"]?.sorted())
        assertEquals(listOf("h1"), repo.readingPlanFlow.value.todayReadUids)

        // Running again with same signature is a no-op
        val removedSecond = repo.sanitizeReadStatesAgainstValidUids(validUids, catalogSignature = "sig_v1")
        assertEquals(0, removedSecond)
    }

    @Test
    fun `per-book bookmark persists and resolveResumeTarget handles edge cases`() {
        val db = MishkatUserDatabase.getInstance(context)
        val repo = UserDataRepository(db)
        val key = BookBookmarkKeys.book("bukhari", "book_1")

        repo.saveBookBookmarkDb(
            scopeKey = key,
            scopeType = "book",
            lastHadithId = "h3",
            lastIndex = 2,
            updatedAt = 5000L
        )
        val saved = repo.bookBookmarksFlow.value[key]
        assertNotNull(saved)
        assertEquals("h3", saved!!.lastHadithId)
        assertEquals(2, saved.lastIndex)

        val ids = listOf("h1", "h2", "h3", "h4")

        // First-time open (no bookmark, nothing read)
        val firstTime = resolveResumeTarget(null, ids, emptySet())
        assertTrue(firstTime.isFirstTime)
        assertFalse(firstTime.isCompleted)
        assertEquals(0, firstTime.targetIndex)

        // Exact ID resume
        val exact = resolveResumeTarget(saved, ids, setOf("h1", "h2"))
        assertFalse(exact.isFirstTime)
        assertFalse(exact.isCompleted)
        assertEquals(2, exact.targetIndex)
        assertEquals("h3", exact.targetHadithId)

        // Fallback to clamped index when ID no longer exists in list
        val movedBookmark = saved.copy(lastHadithId = "missing_id", lastIndex = 99)
        val fallback = resolveResumeTarget(movedBookmark, ids, setOf("h1"))
        assertEquals(ids.lastIndex, fallback.targetIndex)
        assertEquals("h4", fallback.targetHadithId)

        // Completed state when all hadiths in scope are read
        val done = resolveResumeTarget(saved, ids, ids.toSet())
        assertTrue(done.isCompleted)

        // Clear resets bookmark
        repo.clearBookBookmarkDb(key)
        assertNull(repo.bookBookmarksFlow.value[key])
    }

    @Test
    fun `grades repository parses jsonl lines activates smart fallback only when missing and prioritizes real stream`() = runBlocking {
        // 1. Missing-asset case simulated via assetStreamProvider -> Smart Fallback Preview Mode
        val missingRepo = HadithGradesRepository(context) { assetPath ->
            throw java.io.FileNotFoundException(assetPath)
        }
        missingRepo.loadAsync(force = true)

        assertFalse(missingRepo.hasGradesAssetFlow.value)
        assertTrue(missingRepo.assetMissingFlow.value)
        assertFalse(missingRepo.statsFlow.value.isFromGradesFile)

        // Deterministic preview fallback populates all 5 grade categories
        val sampleUids = buildList {
            add("bukhari:1")
            add("muslim:1")
            repeat(120) { idx -> add("abudawud:${idx + 1}") }
        }
        missingRepo.populatePreviewFallbackIfMissing(sampleUids)
        assertTrue(missingRepo.isPreviewFallbackFlow.value)
        assertTrue(missingRepo.statsFlow.value.isPreviewFallback)
        assertTrue(missingRepo.statsFlow.value.hasDisplayableGrades)
        assertEquals(HadithGradeCategory.SAHIH, missingRepo.gradesMapFlow.value["bukhari:1"]?.category)
        assertEquals(HadithGradeCategory.SAHIH, missingRepo.gradesMapFlow.value["muslim:1"]?.category)
        assertTrue(missingRepo.statsFlow.value.sahih > 0)
        assertTrue(missingRepo.statsFlow.value.hasan > 0)
        assertTrue(missingRepo.statsFlow.value.disputed > 0)
        assertTrue(missingRepo.statsFlow.value.weak > 0)
        assertTrue(missingRepo.statsFlow.value.fabricated > 0)
        assertEquals(
            HadithGradesRepository.generatePreviewGradesMap(sampleUids),
            HadithGradesRepository.generatePreviewGradesMap(sampleUids)
        )

        // Real GZIP JSONL stream takes 100% priority and disables preview fallback completely
        val realJsonl = listOf(
            """{"uid":"bukhari:1","grade":"صحيح","scholar":"البخاري"}""",
            """{"uid":"abudawud:1","grade":"ضعيف","scholar":"الألباني"}"""
        ).joinToString("\n")
        val gzBytes = java.io.ByteArrayOutputStream().use { baos ->
            java.util.zip.GZIPOutputStream(baos).use { gz ->
                gz.write(realJsonl.toByteArray(Charsets.UTF_8))
            }
            baos.toByteArray()
        }
        missingRepo.loadFromStreamForTest(java.io.ByteArrayInputStream(gzBytes))
        assertTrue(missingRepo.hasGradesAssetFlow.value)
        assertFalse(missingRepo.isPreviewFallbackFlow.value)
        assertFalse(missingRepo.assetMissingFlow.value)
        assertEquals(2, missingRepo.gradesMapFlow.value.size)
        assertTrue(missingRepo.statsFlow.value.isFromGradesFile)
        assertFalse(missingRepo.statsFlow.value.isPreviewFallback)

        // Subsequent fallback attempts MUST be ignored once real grades are loaded
        missingRepo.populatePreviewFallbackIfMissing(sampleUids)
        assertEquals(2, missingRepo.gradesMapFlow.value.size)
        assertFalse(missingRepo.isPreviewFallbackFlow.value)

        // 2. Real bundled assets/data/hadith_grades.jsonl.gz in production path loads 40k+ entries and ignores fallback
        val realRepo = HadithGradesRepository(context)
        realRepo.loadAsync(force = true)
        assertTrue(realRepo.hasGradesAssetFlow.value)
        assertFalse(realRepo.assetMissingFlow.value)
        assertTrue(realRepo.statsFlow.value.isFromGradesFile)
        assertFalse(realRepo.statsFlow.value.isPreviewFallback)
        assertTrue(realRepo.gradesMapFlow.value.size > 40_000)
        realRepo.populatePreviewFallbackIfMissing(sampleUids)
        assertFalse(realRepo.isPreviewFallbackFlow.value)

        val parsed = listOfNotNull(
            HadithGradesRepository.parseJsonLine("""{"uid":"1","grade":"صحيح","scholar":"البخاري"}"""),
            HadithGradesRepository.parseJsonLine("""{"uid":"2","grade":"حسن صحيح","scholar":"الترمذي"}"""),
            HadithGradesRepository.parseJsonLine("""{"uid":"3","grade":"حسن","scholar":"الألباني"}"""),
            HadithGradesRepository.parseJsonLine("""{"uid":"4","grade":"مختلف فيه","scholar":"أحمد"}"""),
            HadithGradesRepository.parseJsonLine("""{"uid":"5","grade":"ضعيف","scholar":"أبو داود"}"""),
            HadithGradesRepository.parseJsonLine("""{"uid":"6","grade":"موضوع","scholar":"ابن الجوزي"}"""),
            HadithGradesRepository.parseJsonLine("""invalid json""")
        )
        assertEquals(6, parsed.size)

        val stats = HadithGradesRepository.computeStatsFromEntries(parsed, isFromGradesFile = true)
        assertEquals(6, stats.total)
        assertEquals(2, stats.sahih)
        assertEquals(1, stats.hasan)
        assertEquals(3, stats.acceptedCount)
        assertEquals(1, stats.disputed)
        assertEquals(1, stats.weak)
        assertEquals(1, stats.fabricated)
        assertEquals(2, stats.warningCount)
        assertEquals("47,159", EncyclopediaGradeStats.formatNumber(47159))

        // Composite filter checks
        assertTrue(HadithGradeFilters.matches(HadithGradeFilters.ACCEPTED, parsed[0]))
        assertTrue(HadithGradeFilters.matches(HadithGradeFilters.ACCEPTED, parsed[2]))
        assertFalse(HadithGradeFilters.matches(HadithGradeFilters.ACCEPTED, parsed[4]))
        assertTrue(HadithGradeFilters.matches(HadithGradeFilters.WARNING, parsed[4]))
        assertTrue(HadithGradeFilters.matches(HadithGradeFilters.WARNING, parsed[5]))
        assertFalse(HadithGradeFilters.matches(HadithGradeFilters.WARNING, parsed[0]))
    }

    @Test
    fun `copy helper appends grade and scholar line without duplicating`() {
        val entry = HadithGradeEntry(
            uid = "bukhari:1",
            grade = "صحيح",
            scholar = "البخاري",
            category = HadithGradeCategory.SAHIH
        )
        val line = HadithCopyHelper.buildGradeLine(entry)
        assertEquals("الدرجة: صحيح — المُخرِّج: البخاري", line)

        val first = HadithCopyHelper.appendGradeToAttribution("\n\n— صحيح البخاري (#1)", entry)
        assertTrue(first.contains("الدرجة: صحيح — المُخرِّج: البخاري"))

        val second = HadithCopyHelper.appendGradeToAttribution(first, entry)
        assertEquals(first, second)
    }

    @Test
    fun `spotlight tour has 23 ordered manual steps with 5 detail stations and exact 47159 wording`() {
        val steps = MishkatSpotlightSteps.all
        assertEquals(23, steps.size)
        assertEquals(SpotlightKeys.WELCOME_INTRO, steps.first().key)
        assertFalse(steps.first().requiresTarget)
        assertEquals("47,159 حديثاً نبوياً من 18 مصنفاً معتمداً.", steps.first().bullets.first())
        assertEquals(SpotlightKeys.HOME_SEARCH_HERO, steps[1].key)
        assertTrue(steps[1].description.contains("47,159 حديثاً نبوياً"))
        assertFalse(steps.first().bullets.first().contains("أكثر من"))
        assertFalse(steps[1].description.contains("أكثر من"))

        val detailSteps = steps.filter { it.screen == SpotlightScreen.HADITH_DETAIL }
        assertEquals(
            listOf(
                SpotlightKeys.DETAIL_READING_CONTROLS,
                SpotlightKeys.DETAIL_HEADER_GRADE_READ,
                SpotlightKeys.DETAIL_ACTION_BAR,
                SpotlightKeys.DETAIL_EXPLANATION_TAKHRIJ,
                SpotlightKeys.DETAIL_NOTES_RELATED
            ),
            detailSteps.map { it.key }
        )
        assertEquals(5, detailSteps[2].bullets.size)

        val navHistory = mutableListOf<SpotlightScreen>()
        var finishCalls = 0
        val controller = SpotlightTourController(
            steps = steps,
            onNavigateToScreen = { navHistory.add(it) },
            onFinishedOrSkipped = { finishCalls++ }
        )

        assertFalse(controller.isActive)
        controller.start(fromBeginning = true)
        assertTrue(controller.isActive)
        assertEquals(0, controller.currentIndex)
        assertEquals(SpotlightKeys.WELCOME_INTRO, controller.currentStep?.key)
        assertEquals(SpotlightScreen.HOME, navHistory.last())

        // Step manually through all 23 steps
        repeat(22) {
            controller.next()
        }
        assertTrue(controller.isLastStep)
        assertEquals(SpotlightScreen.HADITH_DETAIL, controller.currentStep?.screen)

        // Back button steps backward accurately
        controller.previous()
        assertEquals(21, controller.currentIndex)
        controller.next()
        assertEquals(22, controller.currentIndex)

        // Pressing next on last step finishes and triggers callback
        controller.next()
        assertFalse(controller.isActive)
        assertEquals(1, finishCalls)

        // Verify expected phase transitions occurred in order
        assertTrue(navHistory.contains(SpotlightScreen.ENCYCLOPEDIA_COLLECTIONS))
        assertTrue(navHistory.contains(SpotlightScreen.ENCYCLOPEDIA_TOPICS))
        assertTrue(navHistory.contains(SpotlightScreen.SEARCH))
        assertTrue(navHistory.contains(SpotlightScreen.SAVED))
        assertTrue(navHistory.contains(SpotlightScreen.MORE))
        assertTrue(navHistory.contains(SpotlightScreen.HADITH_DETAIL))

        // Persistence of hasSeenSpotlightTour in ExtendedStorage (SQLite app_preferences)
        val db = MishkatUserDatabase.getInstance(context)
        val repo = UserDataRepository(db)
        val storage = ExtendedStorage(repo)
        assertFalse(storage.prefsFlow.value.hasSeenSpotlightTour)
        storage.setHasSeenSpotlightTour(true)
        assertTrue(storage.prefsFlow.value.hasSeenSpotlightTour)
    }

    @Test
    fun `random hadith extracts pure matn and persists grade filter defaulting to sahih`() {
        val longChain = "حَدَّثَنَا الْحُمَيْدِيُّ عَبْدُ اللَّهِ بْنُ الزُّبَيْرِ قَالَ حَدَّثَنَا سُفْيَانُ عَنْ عُمَرَ قَالَ سَمِعْتُ رَسُولَ اللَّهِ ﷺ يَقُولُ: إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى"
        val extracted = com.example.mishkat.data.search.SearchEngine.extractPureMatnText(longChain, longChain)
        assertFalse(extracted.startsWith("حَدَّثَنَا"))
        assertTrue(extracted.contains("إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ"))

        val db = MishkatUserDatabase.getInstance(context)
        val repo = UserDataRepository(db)
        val storage = ExtendedStorage(repo)
        assertEquals(HadithGradeFilters.SAHIH, storage.prefsFlow.value.randomHadithGradeFilter)
        storage.setRandomHadithGradeFilter(HadithGradeFilters.HASAN)
        assertEquals(HadithGradeFilters.HASAN, storage.prefsFlow.value.randomHadithGradeFilter)
        storage.setRandomHadithGradeFilter(HadithGradeFilters.ALL)
        assertEquals(HadithGradeFilters.ALL, storage.prefsFlow.value.randomHadithGradeFilter)
    }

    @Test
    fun `spotlight dynamic filtering skips hidden targets renumbers counter and enforces unique targetKey binding`() {
        val steps = MishkatSpotlightSteps.all
        // Strict 1:1 unique anchor binding across every step
        assertEquals(steps.size, steps.map { it.targetKey }.distinct().size)

        val controller = SpotlightTourController(steps = steps)
        // Simulate empty/missing continue section on first launch
        controller.registerTarget(
            SpotlightKeys.HOME_CONTINUE,
            androidx.compose.ui.geometry.Rect.Zero,
            20f
        )
        assertFalse(controller.hasValidTarget(SpotlightKeys.HOME_CONTINUE))

        controller.start(
            fromBeginning = true,
            isStepVisibleOverride = { it.targetKey != SpotlightKeys.HOME_CONTINUE }
        )
        assertEquals(22, controller.totalSteps)
        assertEquals(SpotlightKeys.HOME_SEARCH_HERO, controller.also {
            assertEquals(SpotlightKeys.WELCOME_INTRO, it.currentStep?.targetKey)
            it.next()
        }.currentStep?.targetKey)
        controller.next()
        // Must jump directly to HOME_WIRD — NEVER show HOME_CONTINUE card over HOME_WIRD
        assertEquals(SpotlightKeys.HOME_WIRD, controller.currentStep?.targetKey)

        // Runtime safety net: skipping an unavailable step removes & renumbers totalSteps immediately
        controller.skipCurrentUnavailableStep(direction = 1)
        assertEquals(21, controller.totalSteps)
        assertEquals(SpotlightKeys.HOME_DAILY_HADITH, controller.currentStep?.targetKey)
    }

    @Test
    fun `spotlight welcome modal renders intro copy starts tour at step 02 and skips cleanly`() {
        var skippedOrFinished = 0
        val controller = SpotlightTourController(
            steps = MishkatSpotlightSteps.all,
            onFinishedOrSkipped = { skippedOrFinished++ }
        )
        controller.registerTarget(
            SpotlightKeys.HOME_SEARCH_HERO,
            androidx.compose.ui.geometry.Rect(20f, 120f, 360f, 220f),
            24f
        )
        controller.start(fromBeginning = true)

        composeRule.setContent {
            MishkatTheme(reduceMotion = true) {
                SpotlightTourOverlay(controller = controller)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("spotlight_welcome_card").assertIsDisplayed()
        composeRule.onNodeWithText("مرحباً بك في مشكاة").assertIsDisplayed()
        composeRule.onNodeWithText("موسوعة الحديث النبوي الشريف المتكاملة دون إنترنت").assertIsDisplayed()
        composeRule.onNodeWithText("01 / 23").assertIsDisplayed()
        composeRule.onNodeWithTag("spotlight_next_btn").performScrollTo()
        composeRule.onNodeWithText("ابدأ الجولة التعريفية").assertIsDisplayed()
        composeRule.onNodeWithTag("spotlight_skip_btn").performScrollTo()
        composeRule.onNodeWithText("تخطي الجولة").assertIsDisplayed()

        // Clicking "ابدأ الجولة التعريفية" advances to Step 02 / 23 (Home Search Hero)
        composeRule.onNodeWithTag("spotlight_next_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, controller.currentIndex)
        assertEquals(SpotlightKeys.HOME_SEARCH_HERO, controller.currentStep?.targetKey)
        composeRule.onNodeWithText("02 / 23").assertIsDisplayed()

        // Simulate tall target (e.g., Daily Hadith filling almost the whole screen) and verify controls stay strictly in screen bounds
        controller.registerTarget(
            SpotlightKeys.HOME_WIRD,
            androidx.compose.ui.geometry.Rect(20f, 120f, 360f, 240f),
            20f
        )
        controller.registerTarget(
            SpotlightKeys.HOME_DAILY_HADITH,
            androidx.compose.ui.geometry.Rect(20f, 120f, 1000f, 2350f),
            20f
        )
        // Jump to HOME_DAILY_HADITH step
        while (controller.currentStep?.targetKey != SpotlightKeys.HOME_DAILY_HADITH && controller.isActive) {
            controller.next()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("spotlight_tooltip_card").assertIsDisplayed()
        composeRule.onNodeWithTag("spotlight_next_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("spotlight_prev_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("spotlight_skip_btn").assertIsDisplayed()

        // Restart & click "تخطي الجولة" on Welcome Card exits immediately
        controller.start(fromBeginning = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("spotlight_skip_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(controller.isActive)
        assertEquals(1, skippedOrFinished)
    }
}
