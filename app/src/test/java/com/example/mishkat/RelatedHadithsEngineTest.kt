package com.example.mishkat

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.data.search.RelatedRelationType
import com.example.mishkat.data.search.SearchEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RelatedHadithsEngineTest {

    @Test
    fun `enhanced related hadiths engine guarantees zero self-refs zero dupes valid links and measures latency`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val searchEngine = SearchEngine(context)
        val items = searchEngine.getAllCatalogItemsForAudit()
        assertEquals(47159, items.size)

        val validUids = items.map { it.safeUid }.toHashSet()
        // Pick deterministic diverse sample across collections
        val step = (items.size / 15).coerceAtLeast(1)
        val sample = (0 until 15).map { items[it * step] }

        // Warm up index once
        val warmup = searchEngine.getHadithsByUids(listOf(sample.first().safeUid)).first().first
        val indexWarmStart = System.currentTimeMillis()
        searchEngine.getRelatedHadithsEnhanced(warmup, limit = 10)
        val indexWarmMs = System.currentTimeMillis() - indexWarmStart

        var totalResults = 0
        var totalLatencyMs = 0L
        val typeCounts = LinkedHashMap<RelatedRelationType, Int>()

        for (item in sample) {
            val h = searchEngine.getHadithsByUids(listOf(item.safeUid)).first().first
            val t0 = System.currentTimeMillis()
            val results = searchEngine.getRelatedHadithsEnhanced(h, limit = 10)
            totalLatencyMs += (System.currentTimeMillis() - t0)

            assertTrue("Should not exceed limit", results.size <= 10)
            val seen = HashSet<String>()
            for (r in results) {
                assertNotEquals("Never recommend self", h.uniqueId, r.hadith.uniqueId)
                assertTrue("Never duplicate recommendations", seen.add(r.hadith.uniqueId))
                assertTrue("Every link must resolve to real catalog UID", r.hadith.uniqueId in validUids)
                assertTrue("Confidence above weak-match floor", r.confidencePercent in 28..100)
                assertTrue("Reason must be non-blank Arabic explanation", r.reasonAr.isNotBlank())
                typeCounts[r.relationType] = (typeCounts[r.relationType] ?: 0) + 1
            }
            totalResults += results.size
        }

        val avgResults = totalResults.toFloat() / sample.size
        val avgLatency = totalLatencyMs.toFloat() / sample.size
        println("=== RELATED HADITHS BENCHMARK ===")
        println("indexBuildPlusFirstQueryMs=$indexWarmMs")
        println("sampled=${sample.size}, avgResults=$avgResults, avgQueryLatencyMs=$avgLatency")
        println("relationTypeCounts=$typeCounts")
        println("=== END RELATED HADITHS BENCHMARK ===")

        assertTrue("Average latency after index warm-up should stay practical", avgLatency < 2000f)
    }

    @Test
    fun `curated parallel-narration benchmark measures real precision and recall`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val searchEngine = SearchEngine(context)
        val items = searchEngine.getAllCatalogItemsForAudit()

        // Find real parallel narrations sharing identical normalized matn across distinct collections
        val byNormMatn = items
            .filter { ArabicNormalizer.normalize(it.matn.ifBlank { it.txt }).length >= 45 }
            .groupBy { ArabicNormalizer.normalize(it.matn.ifBlank { it.txt }) }
            .values
            .filter { group -> group.map { it.cid }.distinct().size >= 2 }
            .take(5)

        assertTrue("Real corpus must contain cross-collection parallel narrations", byNormMatn.size >= 3)

        var truePositives = 0
        var totalExpected = 0
        var totalPredicted = 0

        for (group in byNormMatn) {
            val queryItem = group.first()
            val expectedUids = group.drop(1).map { it.safeUid }.toSet()
            val queryHadith = searchEngine.getHadithsByUids(listOf(queryItem.safeUid)).first().first
            val results = searchEngine.getRelatedHadithsEnhanced(queryHadith, limit = 12)
            val predictedUids = results.map { it.hadith.uniqueId }.toSet()

            val hits = expectedUids.intersect(predictedUids).size
            truePositives += hits
            totalExpected += expectedUids.size
            totalPredicted += results.count {
                it.relationType == RelatedRelationType.OTHER_NARRATION ||
                    it.relationType == RelatedRelationType.PARALLEL_COLLECTION_NARRATION
            }
        }

        val recall = if (totalExpected > 0) truePositives.toDouble() / totalExpected else 0.0
        val precisionProxy = if (totalPredicted > 0) truePositives.toDouble() / totalPredicted else 0.0
        println("=== PARALLEL NARRATION EVALUATION ===")
        println("groups=${byNormMatn.size}, expected=$totalExpected, truePositives=$truePositives, predictedOtherNarration=$totalPredicted")
        println("measuredRecall=${"%.3f".format(recall)}, measuredOtherNarrationPrecision=${"%.3f".format(precisionProxy)}")
        println("=== END PARALLEL NARRATION EVALUATION ===")

        assertTrue("Parallel narration recall should detect most identical cross-collection matns", recall >= 0.70)
    }
}
