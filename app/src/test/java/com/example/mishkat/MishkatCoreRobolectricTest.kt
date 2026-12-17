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
}
