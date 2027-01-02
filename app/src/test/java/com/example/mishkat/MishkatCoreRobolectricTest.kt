package com.example.mishkat

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.mishkat.data.local.ExtendedStorage
import com.example.mishkat.data.repository.HadithRepository
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.data.search.HadithTextHighlighter
import com.example.mishkat.data.search.SearchEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MishkatCoreRobolectricTest {

    @Test
    fun `matn highlighter excludes narrator chain and starts at prophetic formula`() {
        val sample = "عن أبي هريرة رضي الله عنه، قال: قال رسول الله صلى الله عليه وسلم: «من كان يؤمن بالله واليوم الآخر فليقل خيراً أو ليصمت»."
        val range = HadithTextHighlighter.findMatnHighlightRange(sample)
        assertNotNull("Expected prophetic marker to be detected", range)
        val highlighted = sample.substring(range!!.first, range.last + 1)
        assertTrue(
            "Highlight must start with قال رسول الله صلى الله عليه وسلم, got: $highlighted",
            highlighted.startsWith("قال رسول الله صلى الله عليه وسلم")
        )
        assertFalse(
            "Narrator chain must NOT be inside highlighted range",
            highlighted.contains("أبي هريرة")
        )

        val annotated = HadithTextHighlighter.buildHighlightedHadithAnnotatedString(
            fullText = sample,
            matnHighlightBg = androidx.compose.ui.graphics.Color.LightGray
        )
        assertEquals("Annotated string must preserve 100% of original diacritics and punctuation", sample, annotated.text)
    }

    @Test
    fun `matn highlighter does not highlight randomly without reliable marker`() {
        val duaText = "الحَمْـدُ لِلّهِ الّذي أَحْـيانا بَعْـدَ ما أَماتَـنا وَإليه النُّـشور"
        val range = HadithTextHighlighter.findMatnHighlightRange(duaText)
        assertNull("Should not highlight randomly when no prophetic marker or split isnad/matn exists", range)
    }

    @Test
    fun `arabic normalizer handles tashkeel hamzas alef maksura and semantic concepts`() {
        val norm = ArabicNormalizer.normalize("إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ")
        assertEquals("انما الاعمال بالنيات", norm)
        val tokens = ArabicNormalizer.extractContentTokens(ArabicNormalizer.normalize("أريد حديث عن فضل الصدقة"))
        assertTrue(tokens.contains("الصدقه"))
        val concepts = ArabicNormalizer.expandSemanticConcepts(tokens)
        assertTrue("Expected semantic expansion for charity", concepts.contains("الزكاه") || concepts.contains("تصدق"))
    }

    @Test
    fun `manifest contains all 18 collections and 47159 records`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = HadithRepository(context)
        val manifest = repo.getManifest()
        assertEquals(18, manifest.collections.size)
        assertEquals(47159, manifest.totalHadiths)
        assertTrue(manifest.collections.any { it.id == "qudsi40" && it.hadithCount == 40 })
        assertTrue(manifest.collections.any { it.id == "hisn" && it.hadithCount == 268 })
    }

    @Test
    fun `hybrid search works across full corpus without duplicates`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = SearchEngine(context)

        // 1. Direct normalized search without tashkeel
        val niyyat = engine.search("إنما الأعمال بالنيات")
        assertTrue("Expected results for إنما الأعمال بالنيات", niyyat.totalMatches > 0)
        assertEquals(
            "Results must have unique IDs",
            niyyat.results.size,
            niyyat.results.map { it.hadith.uniqueId }.toSet().size
        )

        // 2. Semantic/natural query
        val sadaqah = engine.search("حديث عن فضل الصدقة")
        assertTrue("Expected matches for natural charity query", sadaqah.totalMatches > 10)

        // 3. Qudsi filter
        val qudsi = engine.search("يا عبادي", qudsiOnly = true)
        assertTrue("Expected Qudsi matches", qudsi.totalMatches > 0)

        // 4. Narrator + Collection filter
        val bukhari = engine.search("المسلم من سلم المسلمون", collectionFilter = "bukhari")
        assertTrue("Expected Bukhari matches", bukhari.totalMatches > 0)
        assertTrue(bukhari.results.all { it.collectionId == "bukhari" })
    }

    @Test
    fun `encyclopedia hierarchy and real counts match retrieved hadiths`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = SearchEngine(context)
        val categories = engine.getEncyclopediaCategories()
        assertTrue("Expected hierarchical categories", categories.size >= 7)

        val qudsiTopic = engine.getTopics().find { it.id == "qudsi" }
        assertNotNull(qudsiTopic)
        val qudsiItems = engine.getTopicHadiths("qudsi")
        assertEquals(
            "Topic count must equal actual retrieved hadiths",
            qudsiTopic!!.hadithCount,
            qudsiItems.size
        )

        // Direct independent lookup by unique UID
        val firstUid = qudsiItems.first().hadith.uniqueId
        val byUid = engine.getHadithByUid(firstUid)
        assertNotNull("Expected direct access by uniqueId", byUid)
        assertEquals(firstUid, byUid!!.first.uniqueId)
    }

    @Test
    fun `random hadith works offline and avoids consecutive repeat`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = HadithRepository(context)
        val engine = SearchEngine(context)
        val first = engine.getRandomHadith(emptySet(), repo)
        assertTrue(first.first.fullText.isNotBlank())
        val second = engine.getRandomHadith(setOf(first.first.uniqueId), repo)
        assertNotEquals("Consecutive random hadith should not repeat", first.first.uniqueId, second.first.uniqueId)
    }

    @Test
    fun `preferences theme font and note persistence work`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = ExtendedStorage(context)
        storage.setThemeMode("dark")
        storage.setReadingFontSize(20f)
        storage.saveNote("bukhari:1:0001:0", "حديث عظيم في الإخلاص")

        val reloaded = ExtendedStorage(context)
        assertEquals("dark", reloaded.getThemeMode())
        assertEquals(20f, reloaded.prefsFlow.value.readingFontSize, 0.01f)
        assertEquals("حديث عظيم في الإخلاص", reloaded.getNote("bukhari:1:0001:0"))
    }

    @Test
    fun `daily notification scheduler and helper execute safely`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        com.example.mishkat.util.NotificationScheduler.scheduleDaily(app, 8, 30)

        // Without permission on API 33+, helper must return false cleanly
        assertFalse(
            com.example.mishkat.util.NotificationHelper.showHadithNotification(
                context = app,
                title = "حديث اليوم · مِشكاة",
                hadithText = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ",
                narrator = "عمر بن الخطاب",
                source = "صحيح البخاري",
                hadithId = "bukhari:1:0001:0"
            )
        )

        // With permission granted, helper enqueues notification
        org.robolectric.Shadows.shadowOf(app)
            .grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val sent = com.example.mishkat.util.NotificationHelper.showHadithNotification(
            context = app,
            title = "حديث اليوم · مِشكاة",
            hadithText = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ",
            narrator = "عمر بن الخطاب",
            source = "صحيح البخاري",
            hadithId = "bukhari:1:0001:0"
        )
        assertTrue("NotificationHelper should enqueue notification once POST_NOTIFICATIONS is granted", sent)
        com.example.mishkat.util.NotificationScheduler.cancelDaily(app)
    }

    @Test
    fun `repaired bulugh shamail nawawi40 and bukhari records have separated isnad and matn`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = SearchEngine(context)

        val repairedUids = listOf(
            "bulugh:8:0001:75",
            "shamail:6:0001:1",
            "shamail:9:0001:1",
            "shamail:12:0001:7",
            "shamail:25:0001:10",
            "shamail:43:0001:10",
            "shamail:54:0001:3",
            "shamail:56:0001:5",
            "nawawi40:general:0001:3",
            "nawawi40:general:0001:7",
            "bukhari:2:0001:5"
        )
        for (uid in repairedUids) {
            val pair = engine.getHadithByUid(uid)
            assertNotNull("Missing UID $uid in catalog", pair)
            val hadith = pair!!.first
            assertFalse("UID $uid must not have missing matn", hadith.hasMissingMatn)
            assertTrue("UID $uid must have separated isnad and matn", hadith.hasSeparateIsnadAndMatn)
            assertFalse("UID $uid resolvedIsnad must be non-blank", hadith.resolvedIsnad.isNullOrBlank())
            assertFalse("UID $uid resolvedMatn must be non-blank", hadith.resolvedMatn.isNullOrBlank())
            assertNotEquals("UID $uid isnad must not equal matn", hadith.resolvedIsnad, hadith.resolvedMatn)
        }
    }

    @Test
    fun `database safeguard verifies zero records have isnad without matn across catalog and pages`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. Check unified read-only SQLite database (mishkat_hadiths.db)
        val dbManager = com.example.mishkat.data.local.hadithdb.HadithDatabaseManager.getInstance(context)
        val db = dbManager.openReadOnlyBlocking()
        val totalCount = db.rawQuery("SELECT COUNT(*) FROM hadiths", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        assertEquals(47159, totalCount)

        val brokenIds = ArrayList<String>()
        db.rawQuery(
            "SELECT id FROM hadiths WHERE trim(isnad) != '' AND trim(matn) = ''",
            null
        ).use { c ->
            while (c.moveToNext()) brokenIds.add(c.getString(0))
        }
        assertTrue(
            "SQLite DB must have 0 records with non-empty isnad and empty matn, found: $brokenIds",
            brokenIds.isEmpty()
        )

        val duplicatedIds = ArrayList<String>()
        db.rawQuery(
            "SELECT id, isnad, matn, close FROM hadiths WHERE trim(isnad) != '' AND trim(matn) = '' AND trim(close) = ''",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val full = com.example.mishkat.data.local.hadithdb.HadithDatabaseManager
                    .reconstructFullText(c.getString(1), c.getString(2), c.getString(3))
                if (c.getString(1) == full) duplicatedIds.add(c.getString(0))
            }
        }
        assertTrue(
            "SQLite DB must have 0 records with isnad == fullText, found: $duplicatedIds",
            duplicatedIds.isEmpty()
        )

        val ftsCount = db.rawQuery("SELECT COUNT(*) FROM hadiths_fts_docsize", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        assertEquals(47159, ftsCount)

        // 2. Spot check page files in bulugh, shamail, nawawi40 via SQLite repository
        val repo = HadithRepository(context)
        runBlocking {
            val shamailPages = repo.getCollectionDetail("shamail").books.flatMap { it.pages }
            var shamailTotal = 0
            for (pagePath in shamailPages) {
                val pageHadiths = repo.getPageHadiths(pagePath)
                shamailTotal += pageHadiths.size
                assertTrue(
                    "Shamail page $pagePath contains isnad without matn",
                    pageHadiths.none { !it.isnadAr.isNullOrBlank() && it.matnAr.isNullOrBlank() }
                )
            }
            assertEquals(402, shamailTotal)
        }
    }

    @Test
    fun `hadith model guards missing matn and never treats standalone isnad as matn`() {
        val isnadOnlyHadith = com.example.mishkat.data.model.Hadith(
            uid = "test:isnad_only",
            textAr = "حَدَّثَنَا فُلَانٌ عَنْ فُلَانٍ",
            isnadAr = "حَدَّثَنَا فُلَانٌ عَنْ فُلَانٍ",
            matnAr = ""
        )
        assertTrue(isnadOnlyHadith.hasMissingMatn)
        assertNull(isnadOnlyHadith.resolvedMatn)
        assertFalse(isnadOnlyHadith.hasSeparateIsnadAndMatn)
    }

    @Test
    fun `qudsi collection and tashkeel display preferences work properly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = SearchEngine(context)
        val qudsi = engine.getQudsiHadiths()
        assertTrue("Expected Qudsi hadiths", qudsi.size >= 40)

        val storage = ExtendedStorage(context)
        storage.setHighlightMatnEnabled(false)
        storage.setShowTashkeel(false)
        val reloaded = ExtendedStorage(context)
        assertFalse(reloaded.prefsFlow.value.highlightMatnEnabled)
        assertFalse(reloaded.prefsFlow.value.showTashkeel)
        assertEquals("انما الاعمال", ArabicNormalizer.stripTashkeelForDisplay("إِنَّمَا الأَعْمَالُ").replace("إ", "ا").replace("أ", "ا"))
        assertEquals("إِنَّمَا الأَعْمَالُ".filterNot { it in '\u064B'..'\u065F' }, ArabicNormalizer.stripTashkeelForDisplay("إِنَّمَا الأَعْمَالُ"))
    }

    @Test
    fun `hadith type accurately distinguishes prophetic qudsi athar dhikr and chapter headings with tashkeel`() {
        val prophetic = com.example.mishkat.data.model.Hadith(
            uid = "t:1",
            collectionId = "bukhari",
            textAr = "عَنْ عُمَرَ، قَالَ: قَالَ النَّبِيُّ ﷺ: «إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ»"
        )
        assertEquals(com.example.mishkat.data.model.HadithType.PROPHETIC, prophetic.hadithType)
        assertFalse(prophetic.isAthar)

        val qudsi = com.example.mishkat.data.model.Hadith(
            uid = "t:2",
            collectionId = "muslim",
            textAr = "يَقُولُ اللَّهُ تَعَالَى: يَا عِبَادِي إِنِّي حَرَّمْتُ الظُّلْمَ عَلَى نَفْسِي"
        )
        assertEquals(com.example.mishkat.data.model.HadithType.QUDSI, qudsi.hadithType)

        val athar = com.example.mishkat.data.model.Hadith(
            uid = "t:3",
            collectionId = "malik",
            textAr = "قَالَ عُمَرُ بْنُ الْخَطَّابِ رَضِيَ اللَّهُ عَنْهُ: حَاسِبُوا أَنْفُسَكُمْ قَبْلَ أَنْ تُحَاسَبُوا"
        )
        assertEquals(com.example.mishkat.data.model.HadithType.ATHAR, athar.hadithType)
        assertTrue(athar.isAthar)

        val dhikr = com.example.mishkat.data.model.Hadith(
            uid = "t:4",
            collectionId = "hisn",
            textAr = "أَسْتَغْفِرُ اللَّهَ الْعَظِيمَ"
        )
        assertEquals(com.example.mishkat.data.model.HadithType.DHIKR, dhikr.hadithType)

        val heading = com.example.mishkat.data.model.Hadith(
            uid = "t:5",
            collectionId = "bukhari",
            textAr = "بَابُ مَا جَاءَ فِي الْإِخْلَاصِ",
            isnadAr = ""
        )
        assertEquals(com.example.mishkat.data.model.HadithType.CHAPTER_HEADING, heading.hadithType)
    }

    @Test
    fun `reading plan stats and extended customization preferences persist without duplicates`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = ExtendedStorage(context)

        storage.setReadingFontFamily("amiri")
        storage.setReadingLineSpacing(2.0f)
        storage.setShowIsnad(false)
        storage.setDailyGoalTarget(10)

        val schedule = com.example.mishkat.data.local.NotificationScheduleRecord(
            id = "rem_test_1",
            timeStr = "09:15",
            hour = 9,
            minute = 15,
            mode = "qudsi",
            targetValue = "",
            enabled = true
        )
        storage.saveSchedule(schedule)

        storage.recordHadithRead("bukhari:1:0001:0", "bukhari")
        storage.recordHadithRead("bukhari:1:0001:0", "bukhari") // duplicate must not double count
        storage.recordHadithRead("muslim:1:0001:0", "muslim")

        val reloaded = ExtendedStorage(context)
        assertEquals("amiri", reloaded.prefsFlow.value.readingFontFamily)
        assertEquals(2.0f, reloaded.prefsFlow.value.readingLineSpacing, 0.01f)
        assertFalse(reloaded.prefsFlow.value.showIsnad)
        assertEquals(10, reloaded.prefsFlow.value.dailyGoalTarget)
        assertEquals(1, reloaded.scheduleFlow.value.count { it.id == "rem_test_1" })

        val stats = reloaded.readingPlanFlow.value
        assertEquals(2, stats.effectiveTodayCount(reloaded.todayDateKey()))
        assertEquals(2, stats.totalReadCount)
        assertEquals(1, reloaded.getEffectiveStreak())
        assertEquals(1, stats.collectionReadUids["bukhari"]?.size)
        assertEquals(1, stats.collectionReadUids["muslim"]?.size)

        reloaded.setReadingFontFamily("almarai")
        assertEquals("almarai", ExtendedStorage(context).prefsFlow.value.readingFontFamily)
    }

    @Test
    fun `quick jump by number and narrators index work across catalog`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = SearchEngine(context)

        val jumped = engine.findHadithsByNumber("1", collectionFilter = "bukhari")
        assertTrue("Expected hadith #1 in Sahih al-Bukhari", jumped.isNotEmpty())
        assertTrue(jumped.all { it.collectionId == "bukhari" })

        val narrators = engine.getNarratorsIndex()
        assertTrue("Expected non-empty narrators index", narrators.size > 20)
        assertTrue(
            "Narrators index must be sorted descending by hadith count",
            narrators.first().hadithCount >= narrators.last().hadithCount
        )

        val topNarrator = narrators.first()
        val topNarratorHadiths = engine.getHadithsByNarrator(topNarrator.normalizedName, limit = 10)
        assertTrue("Expected hadiths for top narrator ${topNarrator.name}", topNarratorHadiths.isNotEmpty())
    }

    @Test
    fun `search scopes and sort modes work accurately`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = SearchEngine(context)

        val matnRes = engine.search("الاعمال بالنيات", searchScope = "matn")
        assertTrue("Expected matn scope matches", matnRes.totalMatches > 0)

        val narratorRes = engine.search("أبو هريرة", collectionFilter = "bukhari", searchScope = "narrator", limit = 20)
        assertTrue("Expected narrator scope matches in Bukhari", narratorRes.totalMatches > 0)

        val sortedByNum = engine.search(
            "الصلاة",
            collectionFilter = "bukhari",
            searchScope = "matn",
            sortMode = "number",
            limit = 20
        )
        assertTrue("Expected sorted matches", sortedByNum.results.size >= 2)
        val nums = sortedByNum.results.mapNotNull { it.hadith.displayNumber?.filter(Char::isDigit)?.toIntOrNull() }
        if (nums.size >= 2) {
            assertEquals("Results should be sorted ascending by hadith number", nums.sorted(), nums)
        }
    }
}
