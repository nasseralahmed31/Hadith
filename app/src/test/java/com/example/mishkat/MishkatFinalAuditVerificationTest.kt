package com.example.mishkat

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.mishkat.data.audit.CloseContentKind
import com.example.mishkat.data.audit.IsnadAnalyzer
import com.example.mishkat.data.audit.TakhrijCloseParser
import com.example.mishkat.data.model.CatalogItem
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.data.search.RelatedHadithsEngine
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
class MishkatFinalAuditVerificationTest {

    @Test
    fun `takhrij close parser proves exclusive primary partition and multiSource subset`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val items = SearchEngine(context).getAllCatalogItemsForAudit()
        val summary = TakhrijCloseParser.auditAll(items, maxSamples = 10)

        val multiByPrimaryKind = LinkedHashMap<CloseContentKind, Int>()
        val primaryCountsCheck = LinkedHashMap<CloseContentKind, Int>()
        var seenPopulated = 0
        val multiSamples = ArrayList<String>()

        for (item in items) {
            val parsed = TakhrijCloseParser.parse(item) ?: continue
            seenPopulated++
            primaryCountsCheck[parsed.kind] = (primaryCountsCheck[parsed.kind] ?: 0) + 1
            if (parsed.takhrijRefs.size >= 2) {
                multiByPrimaryKind[parsed.kind] = (multiByPrimaryKind[parsed.kind] ?: 0) + 1
                if (multiSamples.size < 4) {
                    multiSamples.add("${parsed.hadithUid} [${parsed.kind}] refs=${parsed.takhrijRefs} raw=${parsed.rawClose.take(90)}")
                }
            }
        }

        val multiBreakdownSum = multiByPrimaryKind.values.sum()
        val checkSum = primaryCountsCheck.values.sum()

        println("=== FINAL AUDIT: TAKHRIJ CLOSE DISCREPANCY PROOF ===")
        println("totalItems=${items.size}, populated=$seenPopulated, empty=${summary.totalEmpty}")
        println("summary.primaryExclusiveSum=${summary.primaryExclusiveSum}, mapCheckSum=$checkSum")
        println("primaryCounts: TAKHRIJ=${summary.takhrijOnlyCount}, MATN_CONTINUATION=${summary.continuationCount}, EDITORIAL_COMMENT=${summary.commentCount}, ENGLISH_REFERENCE=${summary.englishRefCount}, MIXED=${summary.mixedCount}, UNCLASSIFIED=${summary.unclassifiedCount}")
        println("multiSourceTakhrijCount(NON-EXCLUSIVE SUBSET)=${summary.multiSourceTakhrijCount}, sumAcrossKinds=$multiBreakdownSum")
        println("multiSourceByPrimaryKind=$multiByPrimaryKind")
        println("wronglyAddedTotal(primary+multiSrc)=${summary.primaryExclusiveSum + summary.multiSourceTakhrijCount}")
        multiSamples.forEach { println("  multiSample: $it") }
        println("=== END TAKHRIJ CLOSE PROOF ===")

        assertEquals(7132, summary.totalPopulated)
        assertEquals(40027, summary.totalEmpty)
        assertEquals(summary.totalPopulated, summary.primaryExclusiveSum)
        assertEquals(summary.totalPopulated, checkSum)
        assertEquals(summary.multiSourceTakhrijCount, multiBreakdownSum)
        assertTrue("multiSource must strictly be a subset of populated records", summary.multiSourceTakhrijCount <= summary.totalPopulated)
    }

    @Test
    fun `isnad analyzer verifies tahweel isolation compound names qalu and duplicate checks`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val items = SearchEngine(context).getAllCatalogItemsForAudit()
        val summary = IsnadAnalyzer.auditAll(items, maxSamples = 10)

        var consecutiveDupChains = 0
        var totalConsecutiveDups = 0
        val dupSamples = ArrayList<String>()

        var tahweelSample: CatalogItem? = null
        var compoundSample: CatalogItem? = null
        var qaluSample: CatalogItem? = null
        var shortSample: CatalogItem? = null
        var zeroStepSample: CatalogItem? = null

        for (item in items) {
            val parsed = IsnadAnalyzer.parse(item) ?: continue
            // Check duplicate consecutive narrators within the same route
            var foundDup = false
            for (route in parsed.routes) {
                for (i in 0 until route.lastIndex) {
                    if (route[i].normalizedName == route[i + 1].normalizedName) {
                        totalConsecutiveDups++
                        foundDup = true
                        if (dupSamples.size < 4) {
                            dupSamples.add("${parsed.hadithUid}: '${route[i].rawName}' -> '${route[i + 1].rawName}' | raw=${parsed.rawIsnad.take(90)}")
                        }
                    }
                }
            }
            if (foundDup) consecutiveDupChains++

            if (tahweelSample == null && parsed.hasTahweel && parsed.routes.size >= 2 && item.safeUid.startsWith("tirmidhi:")) {
                tahweelSample = item
            }
            if (compoundSample == null && item.isnad.contains("عَبْدُ اللَّهِ بْنُ") && parsed.steps.size >= 4) {
                compoundSample = item
            }
            if (qaluSample == null && (item.isnad.contains("قَالُوا") || item.isnad.contains("قالوا")) && parsed.steps.size >= 3) {
                qaluSample = item
            }
            if (shortSample == null && parsed.steps.size == 1 && item.isnad.length in 15..55) {
                shortSample = item
            }
            if (zeroStepSample == null && parsed.steps.isEmpty() && item.isnad.isNotBlank()) {
                zeroStepSample = item
            }
        }

        // Verify explicit tahweel route isolation (never links tail of route 1 to head of route 2)
        val syntheticTahweel = CatalogItem(
            uid = "test:tahweel:1",
            id = "test-1",
            cid = "test",
            cname = "اختبار",
            bkey = "1",
            bname = "باب",
            num = "1",
            nar = "",
            isnad = "حَدَّثَنَا مُحَمَّدُ بْنُ بَشَّارٍ، حَدَّثَنَا يَحْيَى بْنُ سَعِيدٍ، ح وَحَدَّثَنَا أَحْمَدُ بْنُ حَنْبَلٍ، حَدَّثَنَا سُفْيَانُ، قَالُوا حَدَّثَنَا مَالِكٌ عَنْ نَافِعٍ:",
            matn = "اختبار التحويل",
            txt = "اختبار التحويل",
            grd = ""
        )
        val synParsed = IsnadAnalyzer.parse(syntheticTahweel)!!
        assertTrue("Synthetic tahweel must set hasTahweel=true", synParsed.hasTahweel)
        assertEquals("Synthetic tahweel must split into 2 routes", 2, synParsed.routes.size)
        val synEdges = synParsed.routes.flatMap { route ->
            (0 until route.lastIndex).map { i -> "${route[i + 1].normalizedName}->${route[i].normalizedName}" }
        }.toSet()
        assertFalse(
            "Must NEVER link route-2 head (أحمد بن حنبل) across ح to route-1 tail (يحيى بن سعيد)",
            synEdges.any { it.contains("احمد بن حنبل") && it.contains("يحيي بن سعيد") }
        )
        assertFalse(
            "قالوا must never appear as a narrator step",
            synParsed.steps.any { it.normalizedName == "قالوا" || it.rawName.contains("قالوا") }
        )

        println("=== FINAL AUDIT: ISNAD ANALYZER VERIFICATION ===")
        println("totalWithIsnad=${summary.totalWithIsnad}, without=${summary.totalWithoutIsnad}")
        println("stepDist: zero=${summary.zeroStepsCount}, one=${summary.oneNarratorCount}, two=${summary.twoNarratorsCount}, threePlus=${summary.threeOrMoreNarratorsCount}")
        println("tahweelChainsCount=${summary.tahweelChainsCount}, totalRoutesCount=${summary.totalRoutesCount}")
        println("avgAll=${"%.3f".format(summary.avgChainLength)}, avgNonEmpty=${"%.3f".format(summary.avgChainLengthNonEmpty)}, maxLen=${summary.maxChainLength}")
        println("inferredTeacherStudentPairs=${summary.inferredTeacherStudentPairs}, parallelRouteMatnGroups=${summary.parallelRouteMatnGroups}")
        println("consecutiveDupChains=$consecutiveDupChains, totalConsecutiveDups=$totalConsecutiveDups")
        dupSamples.forEach { println("  dupSample: $it") }
        println("syntheticTahweel: hasTahweel=${synParsed.hasTahweel}, routes=${synParsed.routes.size}, route0=${synParsed.routes[0].map { "${it.transmissionVerb}:${it.rawName}" }}, route1=${synParsed.routes[1].map { "${it.transmissionVerb}:${it.rawName}" }}")

        listOf(
            "TAHWEEL" to tahweelSample,
            "COMPOUND" to compoundSample,
            "QALU" to qaluSample,
            "SHORT" to shortSample,
            "ZERO_STEP" to zeroStepSample
        ).forEach { (label, sample) ->
            if (sample != null) {
                val p = IsnadAnalyzer.parse(sample)!!
                println("SAMPLE[$label] ${p.hadithUid} | hasTahweel=${p.hasTahweel} | routes=${p.routes.size} | steps=${p.steps.size}")
                println("  RAW: ${p.rawIsnad.take(260)}")
                p.routes.forEachIndexed { rIdx, r ->
                    println("  ROUTE[$rIdx]: ${r.joinToString(" -> ") { "${it.transmissionVerb}:${it.rawName}" }}")
                }
            } else {
                println("SAMPLE[$label] NOT_FOUND")
            }
        }
        println("=== END ISNAD ANALYZER VERIFICATION ===")

        assertEquals(36882, summary.totalWithIsnad)
        assertEquals(
            summary.totalWithIsnad,
            summary.zeroStepsCount + summary.oneNarratorCount + summary.twoNarratorsCount + summary.threeOrMoreNarratorsCount
        )
        assertTrue("Corpus must detect real tahweel chains", summary.tahweelChainsCount > 300)
        assertTrue("Total routes must exceed totalWithIsnad when tahweel exists", summary.totalRoutesCount > summary.totalWithIsnad)
    }

    @Test
    fun `related hadiths held-out validation split and negative queries report honest metrics and errors`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val searchEngine = SearchEngine(context)
        val items = searchEngine.getAllCatalogItemsForAudit()
        RelatedHadithsEngine.clearCacheForBenchmark()
        val relEngine = RelatedHadithsEngine(searchEngine)
        val relBuildMs = relEngine.prewarmIndex()

        val allMatnGroups = items
            .filter { ArabicNormalizer.normalizeForComparison(it.matn.ifBlank { it.txt }).length >= 35 }
            .groupBy { ArabicNormalizer.normalizeForComparison(it.matn.ifBlank { it.txt }) }
            .values
            .toList()

        val parallelAll = allMatnGroups
            .filter { g -> g.map { it.cid }.distinct().size >= 2 }
            .sortedBy { ArabicNormalizer.normalizeForComparison(it.first().matn.ifBlank { it.first().txt }).length }

        // Strict disjoint split: odd indices = dev (NOT evaluated here); even indices = held-out test set
        val devSplitCount = parallelAll.filterIndexed { idx, _ -> idx % 2 == 1 }.size
        val heldOutPool = parallelAll.filterIndexed { idx, _ -> idx % 2 == 0 }
        val step = maxOf(1, heldOutPool.size / 30)
        val heldOut30 = heldOutPool.filterIndexed { idx, _ -> idx % step == 0 }.take(30)

        var sumP5 = 0.0
        var sumIdealP5 = 0.0
        var sumP10 = 0.0
        var sumIdealP10 = 0.0
        var sumRecall10 = 0.0
        var sumRR = 0.0
        var parallelCorrect = 0
        var parallelPredicted = 0
        var totalExpected = 0
        var totalFoundInTop10 = 0
        var queryMsSum = 0L
        val colsSeen = HashSet<String>()

        val tpExamples = ArrayList<String>()
        val fpExamples = ArrayList<String>()
        val fnExamples = ArrayList<String>()

        for (group in heldOut30) {
            val qItem = group.first()
            colsSeen.addAll(group.map { it.cid })
            val expectedSet = group.drop(1).map { it.safeUid }.toSet()
            totalExpected += expectedSet.size
            val qHadith = searchEngine.getHadithsByUids(listOf(qItem.safeUid)).first().first
            val t0 = System.currentTimeMillis()
            val results = relEngine.findRelated(qHadith, limit = 10)
            queryMsSum += (System.currentTimeMillis() - t0)

            val top5 = results.take(5).map { it.hadith.uniqueId }
            val top10 = results.take(10).map { it.hadith.uniqueId }
            val relIn5 = top5.count { it in expectedSet }
            val relIn10 = top10.count { it in expectedSet }
            totalFoundInTop10 += relIn10

            sumP5 += relIn5.toDouble() / 5.0
            sumIdealP5 += minOf(expectedSet.size, 5).toDouble() / 5.0
            sumP10 += relIn10.toDouble() / 10.0
            sumIdealP10 += minOf(expectedSet.size, 10).toDouble() / 10.0
            sumRecall10 += relIn10.toDouble() / expectedSet.size.toDouble()

            val firstRank = results.indexOfFirst { it.hadith.uniqueId in expectedSet }
            if (firstRank >= 0) sumRR += 1.0 / (firstRank + 1).toDouble()

            val parPreds = results.filter {
                it.relationType == RelatedRelationType.PARALLEL_COLLECTION_NARRATION ||
                    it.relationType == RelatedRelationType.OTHER_NARRATION
            }
            parallelPredicted += parPreds.size
            parallelCorrect += parPreds.count { it.hadith.uniqueId in expectedSet }

            // Collect real TP / FP / FN examples
            if (tpExamples.size < 3) {
                parPreds.firstOrNull { it.hadith.uniqueId in expectedSet }?.let { hit ->
                    tpExamples.add("Q=${qItem.safeUid} -> TP=${hit.hadith.uniqueId} | type=${hit.relationType} | score=${hit.confidencePercent} | reason=${hit.reasonAr} | matn=${hit.hadith.fullText.take(65)}")
                }
            }
            if (fpExamples.size < 4) {
                parPreds.firstOrNull { it.hadith.uniqueId !in expectedSet }?.let { hit ->
                    fpExamples.add("Q=${qItem.safeUid} -> FP=${hit.hadith.uniqueId} | type=${hit.relationType} | score=${hit.confidencePercent} | reason=${hit.reasonAr} | qMatn=${qItem.matn.take(45)} | fpMatn=${hit.hadith.fullText.take(45)}")
                }
            }
            if (fnExamples.size < 3) {
                val missed = expectedSet.firstOrNull { it !in top10 }
                if (missed != null) {
                    fnExamples.add("Q=${qItem.safeUid} -> FN=$missed | expectedCount=${expectedSet.size} | top10Size=${top10.size}")
                }
            }
        }

        // 15 Negative single-collection unique matn queries (must NOT falsely trigger exact-parallel hits frequently)
        val uniqueCandidates = allMatnGroups
            .filter { it.size == 1 && ArabicNormalizer.normalizeForComparison(it.first().matn.ifBlank { it.first().txt }).length in 60..220 }
        val negStep = maxOf(1, uniqueCandidates.size / 15)
        val negQueries = uniqueCandidates.filterIndexed { idx, _ -> idx % negStep == 0 }.take(15).map { it.first() }
        var negQueriesWithFalseParallel = 0
        var negTotalFalseParallelHits = 0
        val negExamples = ArrayList<String>()
        for (nq in negQueries) {
            val h = searchEngine.getHadithsByUids(listOf(nq.safeUid)).first().first
            val res = relEngine.findRelated(h, limit = 10)
            val falsePar = res.filter {
                it.relationType == RelatedRelationType.PARALLEL_COLLECTION_NARRATION ||
                    it.relationType == RelatedRelationType.OTHER_NARRATION
            }
            if (falsePar.isNotEmpty()) {
                negQueriesWithFalseParallel++
                negTotalFalseParallelHits += falsePar.size
                if (negExamples.size < 3) {
                    val f = falsePar.first()
                    negExamples.add("NEG_Q=${nq.safeUid} -> HIT=${f.hadith.uniqueId} | type=${f.relationType} | score=${f.confidencePercent} | reason=${f.reasonAr} | q=${nq.matn.take(45)} | hit=${f.hadith.fullText.take(45)}")
                }
            }
        }

        val gCount = heldOut30.size.toDouble()
        val p5 = sumP5 / gCount
        val idealP5 = sumIdealP5 / gCount
        val normP5 = if (idealP5 > 0) p5 / idealP5 else 0.0
        val p10 = sumP10 / gCount
        val idealP10 = sumIdealP10 / gCount
        val normP10 = if (idealP10 > 0) p10 / idealP10 else 0.0
        val recall = sumRecall10 / gCount
        val mrr = sumRR / gCount
        val parPrec = if (parallelPredicted > 0) parallelCorrect.toDouble() / parallelPredicted else 0.0
        val f1 = if (parPrec + recall > 0) 2.0 * (parPrec * recall) / (parPrec + recall) else 0.0

        println("=== FINAL AUDIT: HELD-OUT RELATED HADITHS IR EVALUATION ===")
        println("totalParallelGroups=${parallelAll.size}, devSplitExcluded=$devSplitCount, heldOutPool=${heldOutPool.size}, evaluatedHeldOut=${heldOut30.size}, collections=${colsSeen.size}")
        println("relIndexBuildMs=$relBuildMs, avgHeldOutQueryMs=${"%.2f".format(queryMsSum / gCount)}")
        println("totalExpected=$totalExpected, foundInTop10=$totalFoundInTop10")
        println("P@5=${"%.3f".format(p5)}, IdealMaxP@5=${"%.3f".format(idealP5)}, NormalizedP@5=${"%.3f".format(normP5)}")
        println("P@10=${"%.3f".format(p10)}, IdealMaxP@10=${"%.3f".format(idealP10)}, NormalizedP@10=${"%.3f".format(normP10)}")
        println("parallelTypePrecision=${"%.3f".format(parPrec)} ($parallelCorrect/$parallelPredicted), Recall@10=${"%.3f".format(recall)}, F1=${"%.3f".format(f1)}, MRR=${"%.3f".format(mrr)}")
        println("negativeQueries=${negQueries.size}, negWithFalseParallel=$negQueriesWithFalseParallel, negTotalFalseParallelHits=$negTotalFalseParallelHits")
        tpExamples.forEach { println("  TP: $it") }
        fpExamples.forEach { println("  FP: $it") }
        fnExamples.forEach { println("  FN: $it") }
        negExamples.forEach { println("  NEG_FP: $it") }
        println("=== END HELD-OUT IR EVALUATION ===")

        assertEquals(30, heldOut30.size)
        assertTrue("Held-out Recall@10 should remain >= 0.85", recall >= 0.85)
        assertTrue("Held-out MRR should remain >= 0.90", mrr >= 0.90)
    }

    @Test
    fun `search engine verifies pagination pages 1-3 determinism short queries vowelization and cache invalidation`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        SearchEngine.clearSearchCacheForBenchmark()
        val engine = SearchEngine(context)
        val idxMs = engine.prewarmSearchIndex()

        // Pages 1, 2, 3 for "الزكاة" and "الصلاة" across sort modes
        val pageReport = ArrayList<String>()
        for (q in listOf("الزكاة", "الصلاة")) {
            val p1 = engine.search(rawQuery = q, limit = 40, offset = 0, sortMode = "relevance")
            val p2 = engine.search(rawQuery = q, limit = 40, offset = 40, sortMode = "relevance")
            val p3 = engine.search(rawQuery = q, limit = 40, offset = 80, sortMode = "relevance")
            val u1 = p1.results.map { it.hadith.uniqueId }
            val u2 = p2.results.map { it.hadith.uniqueId }
            val u3 = p3.results.map { it.hadith.uniqueId }
            assertEquals(p1.totalMatches, p2.totalMatches)
            assertEquals(p1.totalMatches, p3.totalMatches)
            assertTrue("No dup p1/p2 for $q", u1.toSet().intersect(u2.toSet()).isEmpty())
            assertTrue("No dup p1/p3 for $q", u1.toSet().intersect(u3.toSet()).isEmpty())
            assertTrue("No dup p2/p3 for $q", u2.toSet().intersect(u3.toSet()).isEmpty())

            // Re-run cleanly after cache invalidation to verify deterministic tie-breaking
            SearchEngine.clearSearchCacheForBenchmark()
            val p1Repeat = engine.search(rawQuery = q, limit = 40, offset = 0, sortMode = "relevance")
            assertEquals("Deterministic order required for $q (relevance)", u1, p1Repeat.results.map { it.hadith.uniqueId })
            pageReport.add("$q: total=${p1.totalMatches}, p1=${u1.size}(${p1.searchDurationMs}ms), p2=${u2.size}(${p2.searchDurationMs}ms), p3=${u3.size}(${p3.searchDurationMs}ms), dup=0, det=true")
        }

        // Check determinism for "number" and "collection" sort modes
        for (mode in listOf("number", "collection")) {
            SearchEngine.clearSearchCacheForBenchmark()
            val r1 = engine.search(rawQuery = "الصلاة", limit = 40, offset = 0, sortMode = mode).results.map { it.hadith.uniqueId }
            SearchEngine.clearSearchCacheForBenchmark()
            val r2 = engine.search(rawQuery = "الصلاة", limit = 40, offset = 0, sortMode = mode).results.map { it.hadith.uniqueId }
            assertEquals("Deterministic order required for sortMode=$mode", r1, r2)
        }

        // Short queries
        val shortQueries = listOf("الله", "صل", "ص", "حج")
        val shortReport = shortQueries.map { q ->
            val r = engine.search(rawQuery = q, limit = 10, offset = 0)
            "$q -> total=${r.totalMatches}, ms=${r.searchDurationMs}"
        }

        // Vowelized vs unvowelized equivalence
        val v1 = engine.search(rawQuery = "الصَّلَاةُ", limit = 40, offset = 0)
        val u1 = engine.search(rawQuery = "الصلاة", limit = 40, offset = 0)
        val v2 = engine.search(rawQuery = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ", limit = 40, offset = 0)
        val u2 = engine.search(rawQuery = "انما الاعمال بالنيات", limit = 40, offset = 0)

        println("=== FINAL AUDIT: SEARCH ENGINE VERIFICATION ===")
        println("prewarmIndexMs=$idxMs")
        pageReport.forEach { println("PAGINATION: $it") }
        println("SORT_DETERMINISM: relevance=true, number=true, collection=true")
        shortReport.forEach { println("SHORT_QUERY: $it") }
        println("VOWELIZED_EQ[الصَّلَاةُ vs الصلاة]: vowelized=${v1.totalMatches}, plain=${u1.totalMatches}, top10Same=${v1.results.take(10).map { it.hadith.uniqueId } == u1.results.take(10).map { it.hadith.uniqueId }}")
        println("VOWELIZED_EQ[إنما الأعمال بالنيات]: vowelized=${v2.totalMatches}, plain=${u2.totalMatches}, top10Same=${v2.results.take(10).map { it.hadith.uniqueId } == u2.results.take(10).map { it.hadith.uniqueId }}")
        println("=== END SEARCH ENGINE VERIFICATION ===")

        assertEquals(v1.totalMatches, u1.totalMatches)
        assertEquals(v1.results.map { it.hadith.uniqueId }, u1.results.map { it.hadith.uniqueId })
        assertEquals(v2.totalMatches, u2.totalMatches)
        assertEquals(v2.results.map { it.hadith.uniqueId }, u2.results.map { it.hadith.uniqueId })
    }
}
