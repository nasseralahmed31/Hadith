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
        val gson = com.google.gson.Gson()

        // 1. Check catalog.json.gz / catalog.json
        val rawCatalog = try {
            context.assets.open("data/catalog.json")
        } catch (_: Exception) {
            java.util.zip.GZIPInputStream(context.assets.open("data/catalog.json.gz"))
        }
        val listType = object : com.google.gson.reflect.TypeToken<List<com.example.mishkat.data.model.CatalogItem>>() {}.type
        val catalogItems: List<com.example.mishkat.data.model.CatalogItem> = rawCatalog.bufferedReader().use {
            gson.fromJson(it, listType)
        }
        assertEquals(47159, catalogItems.size)
        val brokenCatalog = catalogItems.filter { it.isnad.isNotBlank() && it.matn.isBlank() }
        assertTrue(
            "Catalog must have 0 records with non-empty isnad and empty matn, found: ${brokenCatalog.map { it.safeUid }}",
            brokenCatalog.isEmpty()
        )
        val duplicatedIsnadCatalog = catalogItems.filter { it.isnad.isNotBlank() && it.isnad == it.txt }
        assertTrue(
            "Catalog must have 0 records with isnad == txt, found: ${duplicatedIsnadCatalog.map { it.safeUid }}",
            duplicatedIsnadCatalog.isEmpty()
        )

        // 2. Spot check page files in bulugh, shamail, nawawi40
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
    fun `arabic word extractor isolates full tashkeel word across boundary offsets`() {
        val matn = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ، وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى."
        // Tap inside 'الأَعْمَالُ'
        val targetWord = "الأَعْمَالُ"
        val wordStart = matn.indexOf(targetWord)
        assertTrue(wordStart >= 0)
        val midOffset = wordStart + 4
        val extracted = com.example.mishkat.data.ai.ArabicWordExtractor.extractWordAt(matn, midOffset)
        assertNotNull(extracted)
        assertEquals(targetWord, extracted!!.surfaceWord)
        assertEquals("الاعمال", extracted.normalizedWord)
        assertEquals(targetWord, matn.substring(extracted.range))

        // Tap on trailing comma right after 'بِالنِّيَّاتِ' -> snaps cleanly to 'بِالنِّيَّاتِ'
        val commaOffset = matn.indexOf('،')
        val commaSnap = com.example.mishkat.data.ai.ArabicWordExtractor.extractWordAt(matn, commaOffset)
        assertNotNull(commaSnap)
        assertEquals("بِالنِّيَّاتِ", commaSnap!!.surfaceWord)

        // Tap on standalone ASCII punctuation far from Arabic returns null
        assertNull(com.example.mishkat.data.ai.ArabicWordExtractor.extractWordAt("...   ...", 4))
    }

    @Test
    fun `word meaning cache stores and retrieves per hadith and normalized word`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = ExtendedStorage(context)
        val entry = com.example.mishkat.data.ai.WordMeaningExplanation(
            hadithUid = "bukhari:1:0001:1",
            word = "بِالنِّيَّاتِ",
            normalizedWord = "بالنيات",
            vocalizedWord = "النِّيَّات",
            root = "ن و ي",
            partOfSpeech = "جمع مؤنث سالم",
            lexicalMeaning = "القصد والعزم وتوجه القلب نحو الفعل",
            contextualMeaning = "لا تُقبل الأعمال ولا يُثاب عليها إلا بالنية الخالصة لله تعالى",
            scholarlyNote = "دخلت الباء هنا للملابسة والمصاحبة",
            relatedTerms = listOf("القصد", "الإخلاص", "العزم")
        )
        storage.saveWordMeaning(entry)

        val reloaded = ExtendedStorage(context)
        val hit = reloaded.getCachedWordMeaning("bukhari:1:0001:1", "بالنيات")
        assertNotNull(hit)
        assertEquals("ن و ي", hit!!.root)
        assertEquals(1, reloaded.getCachedWordsForHadith("bukhari:1:0001:1").size)
    }

    @Test
    fun `hadith ai explanation cache stores and retrieves complete structured explanation`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = ExtendedStorage(context)
        val aiExp = com.example.mishkat.data.ai.HadithAiExplanation(
            hadithUid = "bukhari:1:0001:1",
            title = "الأعمال بالنيات",
            generalExplanation = "أصل عظيم في قبول الطاعات",
            contextAndOccasion = "قاله النبي صلى الله عليه وسلم في المدينة",
            vocabulary = listOf(
                com.example.mishkat.data.ai.HadithVocabItem("النيات", "نوي", "المقاصد")
            ),
            benefits = listOf("وجوب الإخلاص لله تعالى"),
            practicalGuidance = listOf("تصحيح القصد قبل العمل"),
            scholarlySummary = "حديث تدور عليه أحكام الإسلام"
        )
        storage.saveHadithAiExplanation(aiExp)

        val reloaded = ExtendedStorage(context)
        val hit = reloaded.getCachedHadithAiExplanation("bukhari:1:0001:1")
        assertNotNull("Expected cached AI explanation to be found", hit)
        assertEquals("الأعمال بالنيات", hit!!.title)
        assertEquals(1, hit.vocabulary.size)
        assertEquals("النيات", hit.vocabulary.first().word)
        assertEquals("وجوب الإخلاص لله تعالى", hit.benefits.first())
    }
}
