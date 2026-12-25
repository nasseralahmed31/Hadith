package com.example.mishkat

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.mishkat.data.audit.*
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.data.search.RelatedHadithsEngine
import com.example.mishkat.data.search.RelatedRelationType
import com.example.mishkat.data.search.SearchEngine
import com.example.mishkat.data.vocabulary.VocabularyEntry
import com.example.mishkat.data.vocabulary.VocabularyStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MishkatDeepVerificationTest {

    @Test
    fun `arabic normalizer strips invisible unicode preserves original layers and avoids destructive collisions`() = runBlocking {
        val raw = "\uFEFFإِنَّمَا\u200B الأَعْمَالُ\u0640\u0640 بِالنِّيَّاتِ\u00AD ﷺ"
        val layers = ArabicNormalizer.buildTextLayers(raw, rawMatn = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ")
        assertEquals(raw, layers.originalText) // Never mutates original display text
        assertFalse(layers.normalizedText.contains('\u200B'))
        assertFalse(layers.normalizedText.contains('\uFEFF'))
        assertFalse(layers.normalizedText.contains('\u00AD'))
        assertFalse(layers.normalizedText.contains('ﷺ'))
        assertEquals("انما الاعمال بالنيات", layers.normalizedText)
        assertEquals("انما الاعمال بالنيات", ArabicNormalizer.normalizeForComparison(raw))

        // Verify normalization across ALL 47,159 records produces non-empty output & measures exact distinct counts
        val context: Context = ApplicationProvider.getApplicationContext()
        val searchEngine = SearchEngine(context)
        val items = searchEngine.getAllCatalogItemsForAudit()
        val compTexts = items.map { ArabicNormalizer.normalizeForComparison(it.txt) }.toSet()
        val normTexts = items.map { ArabicNormalizer.normalize(it.txt) }.toSet()
        println("=== NORMALIZATION VERIFICATION ===")
        println("total=${items.size}, uniqueNormalize=${normTexts.size}, uniqueCompare=${compTexts.size}")
        println("=== END NORMALIZATION VERIFICATION ===")
        assertTrue(compTexts.size >= normTexts.size)
        assertTrue(compTexts.size > 47000)
    }

    @Test
    fun `vocabulary store enforces source citations supports json import approval and revision undo`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val store = VocabularyStore.createIsolatedForTests(context, "test_vocab_${System.nanoTime()}.db")

        // Rejects entries missing source citation
        val bad = VocabularyEntry(
            entryId = "v_bad",
            hadithUid = "bukhari:1",
            wordOriginal = "الغيب",
            shortMeaning = "ما غاب عن الحس",
            sourceName = ""
        )
        assertFalse(store.upsertEntry(bad))

        // Accepts valid cited entry as draft, then approves, modifies, and reverts
        val valid = VocabularyEntry(
            entryId = "v_1",
            hadithUid = "bukhari:1",
            wordOriginal = "النِّيَّاتِ",
            shortMeaning = "جمع نية: قصد القلب للعمل تقرباً إلى الله",
            sourceName = "اختبار موثوق",
            sourceRef = "مثال اختباري",
            reviewStatus = "draft"
        )
        assertTrue(store.upsertEntry(valid))
        assertEquals(0, store.getEntriesForHadith("bukhari:1", approvedOnly = true).size)

        assertTrue(store.updateReviewStatus("v_1", "approved"))
        assertEquals(1, store.getEntriesForHadith("bukhari:1", approvedOnly = true).size)
        assertTrue("bukhari:1" in store.searchHadithUidsByTerm("النيات", approvedOnly = true))

        assertTrue(store.upsertEntry(valid.copy(shortMeaning = "معنى محدث للمراجعة", reviewStatus = "approved")))
        assertTrue(store.revertLastRevision("v_1"))
        assertEquals("جمع نية: قصد القلب للعمل تقرباً إلى الله", store.getEntriesForHadith("bukhari:1", approvedOnly = true).first().shortMeaning)

        val (imported, skipped) = store.importFromJson(
            """[
                {"entryId":"v_imp_1","hadithUid":"bukhari:2","wordOriginal":"الْوَحْيُ","shortMeaning":"إعلام الله لنبيه","sourceName":"مصدر اختبار","reviewStatus":"draft"},
                {"entryId":"v_imp_bad","hadithUid":"bukhari:2","wordOriginal":"بدون مصدر","shortMeaning":"شرح","sourceName":""}
            ]"""
        )
        assertEquals(1, imported)
        assertEquals(1, skipped)
        val stats = store.getStats()
        assertEquals(2, stats.totalEntries)
        assertEquals(1, stats.approvedEntries)
        assertEquals(1, stats.draftEntries)
        store.close()
    }

    @Test
    fun `safe repair blocks stale hashes detects conflicts and exports json log`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val storage = AuditStorage.createIsolatedForTests(context, "test_repair_v2_${System.nanoTime()}.db")

        val p1 = SafeRepairProposal(
            proposalId = "p_conflict_1",
            targetType = "text",
            targetUid = "bukhari:100",
            fieldName = "txt",
            currentValue = "النص الأصلي القديم",
            proposedValue = "مقترح أول",
            reasonAr = "اختبار تعارض",
            sourceBasis = "unit_test",
            severity = AuditSeverity.MEDIUM,
            status = "new"
        )
        val p2 = p1.copy(proposalId = "p_conflict_2", proposedValue = "مقترح ثانٍ")
        storage.upsertProposals(listOf(p1, p2))

        val loaded = storage.getProposals()
        assertEquals(2, loaded.size)
        assertTrue("Both active proposals targeting same uid+field must flag conflict", loaded.all { it.hasConflict })

        // Stale-record guard rejects approval if live text changed
        assertFalse(storage.updateProposalStatusWithBackup("p_conflict_1", "approved", expectedCurrentValue = "نص مختلف تغير لاحقاً"))
        // Succeeds when live value matches saved SHA-256 hash
        assertTrue(storage.updateProposalStatusWithBackup("p_conflict_1", "approved", expectedCurrentValue = "النص الأصلي القديم"))
        assertTrue(storage.hasBackupForProposal("p_conflict_1"))

        val exportJson = storage.exportRepairLogJson()
        assertTrue(exportJson.contains("p_conflict_1"))
        assertTrue(exportJson.contains("repair_blocked_stale"))
        storage.close()
    }

    @Test
    fun `takhrij close parser and isnad analyzer process full 47159 corpus without fabricating rulings`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val items = SearchEngine(context).getAllCatalogItemsForAudit()
        val closeSum = TakhrijCloseParser.auditAll(items)
        val isnadSum = IsnadAnalyzer.auditAll(items)

        val primaryPartitionSum = closeSum.takhrijOnlyCount + closeSum.continuationCount +
            closeSum.commentCount + closeSum.englishRefCount + closeSum.mixedCount + closeSum.unclassifiedCount

        println("=== CLOSE & ISNAD AUDIT ===")
        println("close.totalPopulated=${closeSum.totalPopulated}, empty=${closeSum.totalEmpty}, primarySum=$primaryPartitionSum")
        println("close.primary: takhrijOnly=${closeSum.takhrijOnlyCount}, cont=${closeSum.continuationCount}, comment=${closeSum.commentCount}, eng=${closeSum.englishRefCount}, mixed=${closeSum.mixedCount}, unclassified=${closeSum.unclassifiedCount}, multiSrc=${closeSum.multiSourceTakhrijCount}")
        println("close.overlaps(nonExclusive): takhrij=${closeSum.overlapTakhrijCount}, cont=${closeSum.overlapContinuationCount}, comment=${closeSum.overlapCommentCount}, eng=${closeSum.overlapEnglishRefCount}, multiSignal=${closeSum.overlapMultiSignalCount}")
        println("isnad: withIsnad=${isnadSum.totalWithIsnad}, without=${isnadSum.totalWithoutIsnad}, zero=${isnadSum.zeroStepsCount}, one=${isnadSum.oneNarratorCount}, two=${isnadSum.twoNarratorsCount}, threePlus=${isnadSum.threeOrMoreNarratorsCount}")
        println("isnad.lengths: avgAll=${"%.3f".format(isnadSum.avgChainLength)}, avgNonEmpty=${"%.3f".format(isnadSum.avgChainLengthNonEmpty)}, maxLen=${isnadSum.maxChainLength}, multiRouteMatns=${isnadSum.parallelRouteMatnGroups}, inferredEdges=${isnadSum.inferredTeacherStudentPairs}")
        println("isnad.topVerbs=${isnadSum.verbCounts.entries.take(8)}")
        isnadSum.sampleParsedChains.take(3).forEach { p ->
            println("isnad.sample[${p.hadithUid}]: steps=${p.steps.size} -> ${p.steps.joinToString(" | ") { "${it.transmissionVerb}:${it.rawName}" }}")
        }
        println("=== END CLOSE & ISNAD AUDIT ===")

        assertEquals(47159, closeSum.totalPopulated + closeSum.totalEmpty)
        assertEquals("Primary close counts must partition totalPopulated exactly", closeSum.totalPopulated, primaryPartitionSum)
        assertEquals(47159, isnadSum.totalWithIsnad + isnadSum.totalWithoutIsnad)
        assertEquals(
            "Step distribution must partition totalWithIsnad",
            isnadSum.totalWithIsnad,
            isnadSum.zeroStepsCount + isnadSum.oneNarratorCount + isnadSum.twoNarratorsCount + isnadSum.threeOrMoreNarratorsCount
        )
        assertTrue("Tashkeel-aware parser must extract substantially more chains", isnadSum.threeOrMoreNarratorsCount > 5000)
        assertTrue(isnadSum.avgChainLength > 1.0f)
        assertTrue(isnadSum.verbCounts.isNotEmpty())
        assertTrue(isnadSum.sampleParsedChains.all { it.noteAr.contains("لا يُصدر حكماً") })
    }

    @Test
    fun `hadith explanation feature is completely removed from codebase classes`() {
        val removed = listOf(
            "com.example.mishkat.data.remote.HadeethEncRemoteApi",
            "com.example.mishkat.data.model.ExplanationResponse",
            "com.example.mishkat.data.model.WordMeaning",
            "com.example.mishkat.ui.screens.ExplanationBottomSheetKt"
        )
        for (fqn in removed) {
            val found = runCatching { Class.forName(fqn) }.isSuccess
            assertFalse("Removed commentary class must not exist: $fqn", found)
        }
    }

    @Test
    fun `full corpus indexed search pagination and 30-group related hadiths ir evaluation`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        SearchEngine.clearSearchCacheForBenchmark()
        val searchEngine = SearchEngine(context)

        val tLoad0 = System.currentTimeMillis()
        val items = searchEngine.getAllCatalogItemsForAudit()
        val catalogLoadMs = System.currentTimeMillis() - tLoad0
        val searchIndexBuildMs = searchEngine.prewarmSearchIndex()

        // Search benchmarks across full 47,159 corpus with separated fetch vs rank timing
        val queries = listOf(
            Triple("انما الاعمال بالنيات", "all", null),
            Triple("الصلاة", "matn", "bukhari"),
            Triple("أبو هريرة", "narrator", null),
            Triple("حدثنا مالك", "isnad", null),
            Triple("الزكاة", "all", null)
        )
        val totalLats = ArrayList<Long>()
        val fetchLats = ArrayList<Long>()
        val rankLats = ArrayList<Long>()
        val matchCounts = ArrayList<Int>()
        for ((q, scope, col) in queries) {
            val resp = searchEngine.search(rawQuery = q, collectionFilter = col, searchScope = scope, limit = 40, offset = 0)
            totalLats.add(resp.searchDurationMs)
            fetchLats.add(resp.fetchDurationMs)
            rankLats.add(resp.rankDurationMs)
            matchCounts.add(resp.totalMatches)
            assertTrue("Query '$q' should return hits", resp.totalMatches > 0)
            assertTrue("Page size must not exceed requested limit", resp.results.size <= 40)
        }

        // Verify offset pagination returns disjoint next page via cached ranked list
        val p1 = searchEngine.search(rawQuery = "الزكاة", limit = 40, offset = 0)
        val p2 = searchEngine.search(rawQuery = "الزكاة", limit = 40, offset = 40)
        val p1Uids = p1.results.map { it.hadith.uniqueId }.toSet()
        val p2Uids = p2.results.map { it.hadith.uniqueId }.toSet()
        assertEquals("Pagination must return exact totalMatches", p1.totalMatches, p2.totalMatches)
        assertTrue("Page 2 must not duplicate Page 1 items", p1Uids.intersect(p2Uids).isEmpty())

        // Separate RelatedHadithsEngine index build time & 30-group diverse IR evaluation
        RelatedHadithsEngine.clearCacheForBenchmark()
        val relEngine = RelatedHadithsEngine(searchEngine)
        val indexBuildMs = relEngine.prewarmIndex()

        val allCandidateGroups = items
            .filter { ArabicNormalizer.normalizeForComparison(it.matn.ifBlank { it.txt }).length >= 35 }
            .groupBy { ArabicNormalizer.normalizeForComparison(it.matn.ifBlank { it.txt }) }
            .values
            .filter { g -> g.map { it.cid }.distinct().size >= 2 }

        // Pick 30 diverse groups spanning different matn lengths (short/medium/long) and collections
        val sortedByLen = allCandidateGroups.sortedBy { ArabicNormalizer.normalizeForComparison(it.first().matn.ifBlank { it.first().txt }).length }
        val step = maxOf(1, sortedByLen.size / 30)
        val parallelGroups = sortedByLen.filterIndexed { idx, _ -> idx % step == 0 }.take(30)

        var sumP5 = 0.0
        var sumP10 = 0.0
        var sumRecall = 0.0
        var sumRR = 0.0
        var queryTimeSumMs = 0L
        var parallelCorrectType = 0
        var parallelTotalType = 0
        val distinctCollectionsInEval = HashSet<String>()

        for (group in parallelGroups) {
            val qItem = group.first()
            distinctCollectionsInEval.addAll(group.map { it.cid })
            val expectedSet = group.drop(1).map { it.safeUid }.toSet()
            val qHadith = searchEngine.getHadithsByUids(listOf(qItem.safeUid)).first().first
            val t0 = System.currentTimeMillis()
            val results = relEngine.findRelated(qHadith, limit = 10)
            queryTimeSumMs += (System.currentTimeMillis() - t0)

            val top5 = results.take(5).map { it.hadith.uniqueId }
            val top10 = results.take(10).map { it.hadith.uniqueId }
            // P@K = relevant in top K / K; Recall@10 = relevant in top 10 / |expected|; MRR = avg(1/rank of first relevant)
            sumP5 += top5.count { it in expectedSet }.toDouble() / 5.0
            sumP10 += top10.count { it in expectedSet }.toDouble() / 10.0
            sumRecall += top10.count { it in expectedSet }.toDouble() / expectedSet.size.toDouble()
            val firstRank = results.indexOfFirst { it.hadith.uniqueId in expectedSet }
            if (firstRank >= 0) sumRR += 1.0 / (firstRank + 1).toDouble()

            val parPreds = results.filter {
                it.relationType == RelatedRelationType.PARALLEL_COLLECTION_NARRATION ||
                    it.relationType == RelatedRelationType.OTHER_NARRATION
            }
            parallelTotalType += parPreds.size
            parallelCorrectType += parPreds.count { it.hadith.uniqueId in expectedSet }
        }

        val gCount = parallelGroups.size.toDouble()
        val avgP5 = sumP5 / gCount
        val avgP10 = sumP10 / gCount
        val avgRecall = sumRecall / gCount
        val avgMRR = sumRR / gCount
        val parallelPrecision = if (parallelTotalType > 0) parallelCorrectType.toDouble() / parallelTotalType else 0.0
        val f1 = if (parallelPrecision + avgRecall > 0) 2.0 * (parallelPrecision * avgRecall) / (parallelPrecision + avgRecall) else 0.0
        val rt = Runtime.getRuntime()
        val usedMemMb = (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0)

        println("=== FULL PERFORMANCE & IR BENCHMARK ===")
        println("catalogLoadMs=$catalogLoadMs, searchIndexBuildMs=$searchIndexBuildMs, usedHeapMb=${"%.1f".format(usedMemMb)}")
        println("searchTotalMs=$totalLats, searchFetchMs=$fetchLats, searchRankMs=$rankLats, searchMatchCounts=$matchCounts")
        println("paginationPage2Ms=${p2.searchDurationMs}, page2FetchMs=${p2.fetchDurationMs}, page2RankMs=${p2.rankDurationMs}, page2Size=${p2.results.size}")
        println("relatedIndexBuildMs=$indexBuildMs, avgRelatedQueryMs=${"%.2f".format(queryTimeSumMs / gCount)}")
        println("evalGroups=${parallelGroups.size}, evalCollections=${distinctCollectionsInEval.size}, parallelTypePrecision=${"%.3f".format(parallelPrecision)} ($parallelCorrectType/$parallelTotalType), recall=${"%.3f".format(avgRecall)}, F1=${"%.3f".format(f1)}, P@5=${"%.3f".format(avgP5)}, P@10=${"%.3f".format(avgP10)}, MRR=${"%.3f".format(avgMRR)}")
        println("=== END FULL PERFORMANCE & IR BENCHMARK ===")

        assertTrue("Recall across 30 diverse parallel groups should stay high", avgRecall >= 0.85)
        assertTrue("MRR should rank exact parallel narrations first", avgMRR >= 0.90)
        assertTrue("Pagination page 2 should be fast (<25ms)", p2.searchDurationMs < 25L)
    }
}
