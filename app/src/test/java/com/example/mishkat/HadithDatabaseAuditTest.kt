package com.example.mishkat

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.mishkat.data.audit.*
import com.example.mishkat.data.local.userdb.MishkatUserDatabase
import com.example.mishkat.data.model.CatalogItem
import com.example.mishkat.data.search.SearchEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HadithDatabaseAuditTest {

    @Test
    fun `full database audit reconciles all 47159 records and keeps user DB read-only`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val searchEngine = SearchEngine(context)
        val storage = AuditStorage.createIsolatedForTests(context, "test_audit_full_${System.nanoTime()}.db")
        val engine = DatabaseAuditEngine(context, searchEngine, storage)

        // Record user DB table counts before audit
        val userDb = MishkatUserDatabase.getInstance(context).readableDatabase
        val beforeFavs = queryCount(userDb, "favorites")
        val beforeNotes = queryCount(userDb, "notes")
        val beforeTags = queryCount(userDb, "tags")
        val beforeCols = queryCount(userDb, "personal_collections")

        val snap = engine.runAudit(
            sections = AuditSection.entries.toList(),
            verifyPageFilesAgainstCatalog = true
        )

        // Print exact measured metrics for factual verification
        println("=== REAL FULL AUDIT METRICS ===")
        println("totalRecords=${snap.inventory.totalRecords}")
        println("distinctUids=${snap.inventory.distinctUids}")
        println("distinctExternalIds=${snap.inventory.distinctExternalIds}")
        println("uniqueExactTexts=${snap.inventory.uniqueExactTexts}")
        println("uniqueNormalizedTexts=${snap.inventory.uniqueNormalizedTexts}")
        println("uniqueNormalizedMatns=${snap.inventory.uniqueNormalizedMatns}")
        println("distinctCollections=${snap.inventory.distinctCollections}")
        println("totalChapters=${snap.inventory.totalChapters}")
        println("totalPages=${snap.inventory.totalPages}")
        println("withTakhrij=${snap.inventory.withTakhrijCount}, withoutTakhrij=${snap.inventory.withoutTakhrijCount}")
        println("withGrade=${snap.inventory.withGradeCount}, withoutGrade=${snap.inventory.withoutGradeCount}")
        println("withIsnad=${snap.inventory.withIsnadCount}, withoutIsnad=${snap.inventory.withoutIsnadCount}")
        println("withWordMeanings=${snap.inventory.withWordMeaningsCount}")
        println("missingMatn=${snap.inventory.missingMatnCount}")
        println("emptyOrInvalidText=${snap.inventory.emptyOrInvalidTextCount}")
        println("chapterHeadingOnly=${snap.inventory.chapterHeadingOnlyCount}")
        println("narrators.uniqueCanonical=${snap.narrators.uniqueCanonicalNarrators}")
        println("narrators.rawStrings=${snap.narrators.totalRawNameStrings}")
        println("narrators.isnadMentions=${snap.narrators.totalIsnadMentions}")
        println("narrators.linkedHadiths=${snap.narrators.totalLinkedHadithRecords}")
        println("narrators.companions=${snap.narrators.companionCount}, tabiin=${snap.narrators.tabiiCount}")
        println("narrators.candidates=${snap.narrators.candidates.size}")
        println("dupClusters=${snap.duplicateClusters.size}")
        println("sources.unknown=${snap.sources.unknownSourcesCount}, missingPages=${snap.sources.missingPageFilesCount}")
        println("sources.dupExtIdGroups=${snap.sources.duplicateExternalIdGroups}, excess=${snap.sources.duplicateExternalIdExcess}")
        println("sources.manifestVsCatalogDelta=${snap.sources.manifestVsCatalogDelta}, indexVsPagesDelta=${snap.sources.indexVsPageFilesDelta}")
        println("sources.misplacedClose=${snap.sources.misplacedCloseContinuationCount}")
        println("grades.missingScholar=${snap.grades.missingScholarCount}, conflictingMatn=${snap.grades.conflictingMatnRulingsCount}")
        println("relations.topics=${snap.relationships.totalTopics}, links=${snap.relationships.totalTopicLinks}, broken=${snap.relationships.brokenTopicLinks}")
        println("sim.sampled=${snap.similarityQuality.sampledCount}, selfRefs=${snap.similarityQuality.selfReferencesCount}, dupRecs=${snap.similarityQuality.duplicateRecommendationsCount}, brokenNav=${snap.similarityQuality.brokenNavigationLinksCount}, avgResults=${snap.similarityQuality.avgResultsPerHadith}, avgLatencyMs=${snap.similarityQuality.avgLatencyMs}")
        println("textIntegrity=${snap.textIntegrity}")
        println("severityCounts=${snap.severityCounts}")
        println("proposals=${snap.proposals.size}, issues=${snap.issues.size}, scanDurationMs=${snap.scanDurationMs}")
        println("closeSummary=populated:${snap.closeSummary.totalPopulated}, takhrijOnly:${snap.closeSummary.takhrijOnlyCount}, cont:${snap.closeSummary.continuationCount}, mixed:${snap.closeSummary.mixedCount}, eng:${snap.closeSummary.englishRefCount}, comment:${snap.closeSummary.commentCount}")
        println("isnadSummary=with:${snap.isnadSummary.totalWithIsnad}, without:${snap.isnadSummary.totalWithoutIsnad}, multiRouteGroups:${snap.isnadSummary.parallelRouteMatnGroups}, inferredEdges:${snap.isnadSummary.inferredTeacherStudentPairs}")
        println("conflictingGradeGroups=${snap.conflictingGradeGroups.size}, vocabTotal=${snap.vocabTotalEntries}, userDbOk=${snap.userDbIntegrityOk}, userDbDupLinks=${snap.userDbDuplicateLinksCount}, fingerprint=${snap.datasetFingerprint}")
        println("=== END REAL FULL AUDIT METRICS ===")

        // Reconciliation invariants
        assertEquals(47159, snap.inventory.totalRecords)
        assertEquals(47159, snap.inventory.distinctUids)
        assertEquals(18, snap.inventory.distinctCollections)
        assertEquals(0, snap.sources.manifestVsCatalogDelta)
        assertEquals(0, snap.sources.indexVsPageFilesDelta)
        assertEquals(0, snap.sources.missingPageFilesCount)
        assertEquals(0, snap.sources.unknownSourcesCount)
        assertEquals(snap.inventory.totalRecords, snap.books.sumOf { it.catalogCount })
        assertEquals(snap.inventory.totalRecords, snap.books.sumOf { it.pageFilesSum })

        // Narrator strict separation invariants
        assertTrue(snap.narrators.uniqueCanonicalNarrators > 0)
        assertTrue(snap.narrators.totalRawNameStrings > 0)
        assertTrue(snap.narrators.totalIsnadMentions >= snap.narrators.totalLinkedHadithRecords)
        assertTrue(snap.narrators.totalIsnadMentions >= snap.narrators.uniqueCanonicalNarrators)

        // Related hadiths quality invariants
        assertEquals(0, snap.similarityQuality.selfReferencesCount)
        assertEquals(0, snap.similarityQuality.duplicateRecommendationsCount)
        assertEquals(0, snap.similarityQuality.brokenNavigationLinksCount)

        // Read-only guarantee on user SQLite DB
        assertEquals(beforeFavs, queryCount(userDb, "favorites"))
        assertEquals(beforeNotes, queryCount(userDb, "notes"))
        assertEquals(beforeTags, queryCount(userDb, "tags"))
        assertEquals(beforeCols, queryCount(userDb, "personal_collections"))

        // Export CSV & JSON reports
        val csv = engine.writeExportFile(snap, "csv")
        val json = engine.writeExportFile(snap, "json")
        assertTrue(csv.exists() && csv.length() > 100)
        assertTrue(json.exists() && json.length() > 200)

        // Snapshot diff comparison works
        val snap2 = snap.copy(snapshotId = "snap_second_test", generatedAtMs = snap.generatedAtMs + 5000L)
        storage.saveSnapshot(snap2)
        val diff = storage.compareWithPrevious(snap2)
        assertNotNull(diff)
        assertEquals(0, diff!!.totalRecordsDelta)

        storage.close()
    }

    @Test
    fun `known distinct historical narrators are protected from merging`() {
        assertTrue(NarratorIdentityResolver.isKnownDistinctPair("أبي بن كعب", "أبو بن كعب"))
        assertTrue(NarratorIdentityResolver.isKnownDistinctPair("أبو بكر الصديق", "أبو بكرة الثقفي"))
        assertTrue(NarratorIdentityResolver.isKnownDistinctPair("جابر بن عبد الله", "جابر بن سمرة"))
        assertTrue(NarratorIdentityResolver.isKnownDistinctPair("عبد الله بن الزبير", "عروة بن الزبير"))
        assertTrue(NarratorIdentityResolver.isKnownDistinctPair("عبد الله بن الزبير", "الزبير بن العوام"))
        assertTrue(NarratorIdentityResolver.isKnownDistinctPair("عروة بن الزبير", "الزبير بن العوام"))
        assertTrue(NarratorIdentityResolver.isKnownDistinctPair("عبد الله بن عمر", "عبد الله بن عمرو بن العاص"))
        assertFalse(NarratorIdentityResolver.isKnownDistinctPair("أبو هريرة", "ابو هريرة"))
    }

    @Test
    fun `text integrity auditor catches all synthetic defects and 3-level duplicates`() {
        val sample = listOf(
            CatalogItem(uid = "t1", cid = "bukhari", bname = "كتاب", txt = ""),
            CatalogItem(uid = "t2", cid = "bukhari", bname = "كتاب", txt = "   \t  "),
            CatalogItem(uid = "t3", cid = "bukhari", bname = "كتاب", txt = "قصير"),
            CatalogItem(uid = "t4", cid = "bukhari", bname = "كتاب", txt = "حدثنا فلان قال \uFFFD \u200B نص تالف يحتوي على ترميز خطأ"),
            CatalogItem(uid = "t5", cid = "bukhari", bname = "كتاب", txt = "قال النبي صلى الله عليه وسلم ___ اختبار ocr نصي"),
            CatalogItem(uid = "t6", cid = "bukhari", bname = "كتاب", txt = "قال النبي قال قال قال رسول الله صلى الله عليه وسلم"),
            CatalogItem(uid = "t7", cid = "bukhari", bname = "كتاب", txt = "باب فضل الصلاة والزكاة"),
            CatalogItem(uid = "t8", cid = "bukhari", bname = "كتاب", txt = "إنما الأعمال بالنيات وإنما لكل امرئ ما نوى", matn = "إنما الأعمال بالنيات وإنما لكل امرئ ما نوى رواه البخاري"),
            CatalogItem(uid = "t9", cid = "bukhari", bname = "كتاب", txt = "إنما الأعمال بالنيات وإنما لكل امرئ ما نوى «بداية غير مغلقة"),
            CatalogItem(uid = "d1", cid = "bukhari", bname = "كتاب", txt = "مَنْ سَلَكَ طَرِيقًا يَلْتَمِسُ فِيهِ عِلْمًا سَهَّلَ اللَّهُ لَهُ طَرِيقًا إِلَى الْجَنَّةِ", matn = "مَنْ سَلَكَ طَرِيقًا يَلْتَمِسُ فِيهِ عِلْمًا سَهَّلَ اللَّهُ لَهُ طَرِيقًا إِلَى الْجَنَّةِ"),
            CatalogItem(uid = "d2", cid = "muslim", bname = "كتاب", txt = "مَنْ سَلَكَ طَرِيقًا يَلْتَمِسُ فِيهِ عِلْمًا سَهَّلَ اللَّهُ لَهُ طَرِيقًا إِلَى الْجَنَّةِ", matn = "مَنْ سَلَكَ طَرِيقًا يَلْتَمِسُ فِيهِ عِلْمًا سَهَّلَ اللَّهُ لَهُ طَرِيقًا إِلَى الْجَنَّةِ"),
            CatalogItem(uid = "d3", cid = "tirmidhi", bname = "كتاب", txt = "من سلك طريقا يلتمس فيه علما سهل الله له طريقا إلى الجنة", matn = "من سلك طريقا يلتمس فيه علما سهل الله له طريقا إلى الجنة")
        )

        val out = TextIntegrityAuditor.auditTextsAndDuplicates(sample)
        assertTrue(out.summary.emptyTextCount >= 1)
        assertTrue(out.summary.whitespaceOnlyCount >= 1)
        assertTrue(out.summary.truncatedOrShortCount >= 1)
        assertTrue(out.summary.garbledArabicCount >= 1)
        assertTrue(out.summary.unicodeEncodingIssuesCount >= 1)
        assertTrue(out.summary.ocrSuspectedCount >= 1)
        assertTrue(out.summary.repeatedWordsCount >= 1)
        assertTrue(out.summary.chapterTitleOverlapCount >= 1)
        assertTrue(out.summary.takhrijOverlapCount >= 1)
        assertTrue(out.summary.abnormalPunctuationCount >= 1)
        assertTrue(
            out.duplicateClusters.any {
                it.level == DuplicateLevel.CROSS_COLLECTION_DUPLICATE || it.level == DuplicateLevel.EXACT_TEXT
            }
        )
        assertTrue(out.duplicateClusters.any { it.level == DuplicateLevel.NORMALIZED_TEXT })
    }

    @Test
    fun `safe repair proposal lifecycle supports backup approval and undo history`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val storage = AuditStorage.createIsolatedForTests(context, "test_repair_${System.nanoTime()}.db")
        val proposal = SafeRepairProposal(
            proposalId = "prop_unit_1",
            targetType = "text",
            targetUid = "bukhari:1",
            fieldName = "txt",
            currentValue = "نص أصلي",
            proposedValue = "نص مقترح مصحح",
            reasonAr = "اختبار دورة الإصلاح الآمن",
            sourceBasis = "manual_test",
            severity = AuditSeverity.MEDIUM
        )
        storage.upsertProposals(listOf(proposal))
        assertTrue(storage.updateProposalStatusWithBackup("prop_unit_1", "approved"))
        assertTrue(storage.hasBackupForProposal("prop_unit_1"))
        assertEquals("approved", storage.getProposals().first().status)

        assertTrue(storage.updateProposalStatusWithBackup("prop_unit_1", "reverted"))
        assertEquals("reverted", storage.getProposals().first().status)

        val log = storage.getHistoryLog(10)
        assertTrue(log.any { it.action == "repair_proposal_approved" })
        assertTrue(log.any { it.action == "repair_proposal_reverted" })
        storage.close()
    }

    private fun queryCount(db: android.database.sqlite.SQLiteDatabase, table: String): Int {
        return db.rawQuery("SELECT COUNT(*) FROM $table", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
    }
}
