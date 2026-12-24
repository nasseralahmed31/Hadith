package com.example.mishkat

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.mishkat.data.local.userdb.*
import com.example.mishkat.data.search.HadithTextHighlighter
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CollectionsTagsAndReadingTest {

    private lateinit var context: Context
    private lateinit var repo: UserDataRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MishkatUserDatabase.resetForTests()
        context.deleteDatabase(MishkatUserDatabase.DATABASE_NAME)
        repo = UserDataRepository(MishkatUserDatabase.getInstance(context))
    }

    @Test
    fun `tag rename keeps tagId and links and enforces normalized uniqueness`() {
        val created = (repo.createTag("الأخلاق", "emerald", "star") as TagMutationResult.Success).tag
        assertTrue(repo.attachTagToHadith("h:1", created.tagId))
        assertTrue(repo.attachTagToHadith("h:2", created.tagId))

        // Duplicate normalized name rejected
        val dup = repo.createTag("الاخلاق", "gold", "tag")
        assertTrue(dup is TagMutationResult.Error)

        // Rename keeps same tagId and all links
        val renamed = (repo.updateTag(created.tagId, "مكارم الأخلاق", "gold", "heart") as TagMutationResult.Success).tag
        assertEquals(created.tagId, renamed.tagId)
        assertEquals("مكارم الأخلاق", renamed.name)
        assertEquals(2, renamed.hadithCount)
        assertEquals(setOf("h:1", "h:2"), repo.getHadithUidsForTags(setOf(created.tagId)).toSet())
    }

    @Test
    fun `multi tag filter supports AND and OR semantics`() {
        val t1 = (repo.createTag("وسم أول") as TagMutationResult.Success).tag
        val t2 = (repo.createTag("وسم ثان") as TagMutationResult.Success).tag
        repo.attachTagToHadith("h:1", t1.tagId)
        repo.attachTagToHadith("h:2", t1.tagId)
        repo.attachTagToHadith("h:2", t2.tagId)
        repo.attachTagToHadith("h:3", t2.tagId)

        val orResult = repo.getHadithUidsForTags(setOf(t1.tagId, t2.tagId), requireAll = false).toSet()
        val andResult = repo.getHadithUidsForTags(setOf(t1.tagId, t2.tagId), requireAll = true).toSet()
        assertEquals(setOf("h:1", "h:2", "h:3"), orResult)
        assertEquals(setOf("h:2"), andResult)
    }

    @Test
    fun `personal collection pin reorder and safe delete never remove user hadith data`() {
        val c1 = (repo.createPersonalCollection("الأولى") as CollectionMutationResult.Success).collection
        val c2 = (repo.createPersonalCollection("الثانية") as CollectionMutationResult.Success).collection
        val tag = (repo.createTag("حفظ خاص") as TagMutationResult.Success).tag

        repo.addHadithToCollection(c1.collectionId, "h:100")
        repo.addHadithToCollection(c1.collectionId, "h:200")
        repo.attachTagToHadith("h:100", tag.tagId)
        repo.saveNoteDb("h:100", "ملاحظة لا يجب حذفها")
        repo.markHadithRead("h:100", "bukhari", "1")

        // Pin second collection -> moves to top
        assertTrue(repo.togglePinCollection(c2.collectionId))
        assertEquals(c2.collectionId, repo.collectionsFlow.value.first().collectionId)

        // Reorder hadiths inside c1
        repo.reorderHadithsInCollection(c1.collectionId, listOf("h:200", "h:100"))
        assertEquals(listOf("h:200", "h:100"), repo.getHadithUidsInCollection(c1.collectionId))

        // Safe delete c1: tag link, note, and read state remain intact!
        assertTrue(repo.deletePersonalCollection(c1.collectionId))
        assertNull(repo.collectionsFlow.value.find { it.collectionId == c1.collectionId })
        assertEquals("ملاحظة لا يجب حذفها", repo.notesFlow.value.find { it.hadithId == "h:100" }?.note)
        assertTrue(repo.hadithTagsMapFlow.value["h:100"].orEmpty().contains(tag.tagId))
        assertTrue(repo.readStatesFlow.value.containsKey("h:100"))
    }

    @Test
    fun `universal markHadithRead preserves firstReadAt increments readCount without double counting`() {
        val r1 = repo.markHadithRead("bukhari:1:1:0", "bukhari", "1")
        assertNotNull(r1)
        assertEquals(1, r1!!.readCount)
        Thread.sleep(15)
        val r2 = repo.markHadithRead("bukhari:1:1:0", "bukhari", "1")
        assertNotNull(r2)
        assertEquals(r1.firstReadAt, r2!!.firstReadAt)
        assertTrue(r2.lastReadAt >= r1.lastReadAt)
        assertEquals(2, r2.readCount)

        // Book read stats count unique hadiths only
        val stats = repo.computeBookReadStats("bukhari", "1", listOf("bukhari:1:1:0", "bukhari:1:2:0"))
        assertEquals(1, stats.readCount)
        assertEquals(2, stats.totalCount)
        assertEquals(50, stats.percentage)
    }

    @Test
    fun `last reading position is stored separately from reading history`() {
        repo.saveLastReadingPosition(
            LastReadingPosition(
                collectionId = "bukhari",
                collectionName = "صحيح البخاري",
                bookKey = "1",
                bookName = "كتاب بدء الوحي",
                pageIndex = 2,
                hadithUid = "bukhari:1:0003:0",
                scrollOffset = 420,
                updatedAt = System.currentTimeMillis()
            )
        )
        val pos = repo.lastReadingPositionFlow.value
        assertNotNull(pos)
        assertEquals("bukhari:1:0003:0", pos!!.hadithUid)
        assertEquals(420, pos.scrollOffset)
        assertTrue("reading_history remains unaffected", repo.historyFlow.value.isEmpty())
    }

    @Test
    fun `multi word arabic search highlighting matches without tashkeel and preserves verbatim text`() {
        val fullText = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ، وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى"
        val ranges = HadithTextHighlighter.findQueryMatchRanges(fullText, listOf("الاعمال", "بالنيات"))
        assertEquals(2, ranges.size)
        val annotated = HadithTextHighlighter.buildHighlightedHadithAnnotatedString(
            fullText = fullText,
            matnHighlightBg = Color.Transparent,
            queryTerms = listOf("الاعمال", "بالنيات"),
            queryHighlightBg = Color.Yellow,
            queryHighlightTextColor = Color.Black,
            highlightMatn = false,
            showTashkeel = true
        )
        assertEquals("Text must remain 100% verbatim for copy/share", fullText, annotated.text)
        assertTrue(annotated.spanStyles.size >= 2)
    }
}
