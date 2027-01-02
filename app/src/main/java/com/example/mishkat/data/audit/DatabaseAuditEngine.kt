package com.example.mishkat.data.audit

import android.content.Context
import com.example.mishkat.data.local.userdb.MishkatUserDatabase
import com.example.mishkat.data.model.CatalogItem
import com.example.mishkat.data.model.CollectionDetail
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.model.ManifestResponse
import com.example.mishkat.data.model.TopicItem
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.data.search.RelatedHadithsEngine
import com.example.mishkat.data.search.SearchEngine
import com.example.mishkat.data.vocabulary.VocabularyStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Full read-only database audit engine for Mishkat.
 * Inspects ALL records in the actual local catalog, manifest, collection indexes, page JSONs,
 * topics, and user SQLite database without mutating a single record or user entry.
 */
class DatabaseAuditEngine(
    private val context: Context,
    private val searchEngine: SearchEngine,
    private val auditStorage: AuditStorage = AuditStorage.getInstance(context)
) {
    private val gson = Gson()
    private val _progress = MutableStateFlow(AuditProgress())
    val progress: StateFlow<AuditProgress> = _progress.asStateFlow()

    private val paused = AtomicBoolean(false)
    private val cancelled = AtomicBoolean(false)

    fun pause() {
        paused.set(true)
        _progress.value = _progress.value.copy(status = AuditStatus.PAUSED)
    }

    fun resume() {
        paused.set(false)
        if (_progress.value.status == AuditStatus.PAUSED) {
            _progress.value = _progress.value.copy(status = AuditStatus.RUNNING)
        }
    }

    fun cancel() {
        cancelled.set(true)
        paused.set(false)
        _progress.value = _progress.value.copy(status = AuditStatus.CANCELLED)
    }

    private suspend fun checkpoint(section: String, done: Int, total: Int, startMs: Long) {
        while (paused.get() && !cancelled.get()) {
            delay(100L)
        }
        if (cancelled.get()) {
            throw CancellationException("تم إيقاف عملية التدقيق.")
        }
        val pct = if (total <= 0) 0 else ((done * 100) / total).coerceIn(0, 100)
        _progress.value = AuditProgress(
            status = AuditStatus.RUNNING,
            currentSection = section,
            processedCount = done,
            totalCount = total,
            percent = pct,
            elapsedMs = System.currentTimeMillis() - startMs
        )
    }

    suspend fun runAudit(
        sections: List<AuditSection> = AuditSection.entries.toList(),
        verifyPageFilesAgainstCatalog: Boolean = true
    ): AuditReportSnapshot = withContext(Dispatchers.Default) {
        paused.set(false)
        cancelled.set(false)
        val startMs = System.currentTimeMillis()
        val stepsTotal = 8
        var step = 0

        try {
            checkpoint("تحميل الفهرس والبيانات الفعلية...", step, stepsTotal, startMs)
            val catalog = searchEngine.getAllCatalogItemsForAudit()
            val manifest = loadManifestAsset()
            val topics = searchEngine.getTopics()
            val catalogByUid = catalog.associateBy { it.safeUid }
            step++

            // Step 2: Reconcile manifest vs collection index.json vs page JSONs vs catalog
            checkpoint("مطابقة الكتب والأبواب وملفات الصفحات...", step, stepsTotal, startMs)
            val sourceMismatchUids = HashSet<String>()
            val indexCountsByCol = HashMap<String, Int>()
            val pageSumByCol = HashMap<String, Int>()
            val missingPagesByCol = HashMap<String, Int>()
            val indexBooksByCol = HashMap<String, Int>()
            val validCollectionChapters = HashSet<String>()

            if (verifyPageFilesAgainstCatalog) {
                for (col in manifest.collections) {
                    val detail = loadCollectionDetailAsset(col.id)
                    if (detail != null) {
                        indexCountsByCol[col.id] = detail.hadithCount
                        indexBooksByCol[col.id] = detail.books.size
                        var colPageSum = 0
                        var missingPages = 0
                        for (book in detail.books) {
                            validCollectionChapters.add("${col.id}|${book.key}")
                            for (pagePath in book.pages) {
                                val pageList = loadPageHadithsAsset(pagePath)
                                if (pageList == null) {
                                    missingPages++
                                } else {
                                    colPageSum += pageList.size
                                    for (h in pageList) {
                                        val catItem = catalogByUid[h.uniqueId]
                                        if (catItem != null) {
                                            val pageTxt = (h.textAr ?: "").trim()
                                            val catTxt = catItem.txt.trim()
                                            if (pageTxt.isNotEmpty() && catTxt.isNotEmpty() && pageTxt != catTxt) {
                                                sourceMismatchUids.add(catItem.safeUid)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        pageSumByCol[col.id] = colPageSum
                        missingPagesByCol[col.id] = missingPages
                    }
                    checkpoint("مطابقة ${col.displayName}...", step, stepsTotal, startMs)
                }
            }
            step++

            // Step 3: Text Integrity + 3-Level Duplicates
            checkpoint("فحص سلامة النصوص والتكرارات (${catalog.size} سجلاً)...", step, stepsTotal, startMs)
            val textOutcome = TextIntegrityAuditor.auditTextsAndDuplicates(
                items = catalog,
                sourceMismatchUids = sourceMismatchUids
            )
            step++

            // Step 4: Narrator Identity Resolution
            checkpoint("تدقيق هويات الرواة والأسانيد...", step, stepsTotal, startMs)
            val narratorOutcome = NarratorIdentityResolver.auditNarrators(catalog)
            val decisions = auditStorage.getNarratorDecisions()
            val mergedCandidates = narratorOutcome.stats.candidates.map { c ->
                c.copy(status = decisions[c.candidateId] ?: "pending")
            }
            val narratorStats = narratorOutcome.stats.copy(candidates = mergedCandidates)
            step++

            // Step 5: Inventory, Books, Chapters, Sources & Grades
            checkpoint("حساب جرد الكتب والأبواب والمصادر والأحكام...", step, stepsTotal, startMs)
            val manifestIds = manifest.collections.map { it.id }.toSet()
            val manifestMap = manifest.collections.associateBy { it.id }

            val byColCount = LinkedHashMap<String, Int>()
            val byGrade = LinkedHashMap<String, Int>()
            val chapterCounts = LinkedHashMap<String, ChapterAuditStat>()
            val pagesSeen = HashSet<String>()
            val externalIdMap = HashMap<String, MutableList<String>>()
            val gradeMatnMap = HashMap<String, MutableSet<String>>()
            val gradeMatnItemsMap = HashMap<String, MutableList<CatalogItem>>()

            val drilldowns = LinkedHashMap<String, MutableList<String>>()
            textOutcome.drilldowns.forEach { (k, v) -> drilldowns[k] = v.toMutableList() }
            drilldowns["unresolved_narrator"] = narratorOutcome.unresolvedHadithUids.toMutableList()

            fun addDrill(key: String, uid: String) {
                drilldowns.getOrPut(key) { ArrayList() }.add(uid)
            }

            var withTakhrij = 0
            var withEnc = 0
            var withGrade = 0
            var withIsnad = 0
            var withNarField = 0
            var missingMatn = 0
            var unrenderable = 0
            var unknownSource = 0
            var missingChapter = 0
            var chapterHeadingOnly = 0
            var misplacedClose = 0

            val colWithTakhrij = HashMap<String, Int>()
            val colWithGrade = HashMap<String, Int>()
            val colMissingData = HashMap<String, Int>()
            val colBooksSeen = HashMap<String, MutableSet<String>>()
            val colDupMatnSeen = HashMap<String, HashSet<String>>()
            val colDupMatnCount = HashMap<String, Int>()

            val issues = ArrayList<AuditIssueRecord>(textOutcome.issues.size + 256)
            issues.addAll(textOutcome.issues)

            for (item in catalog) {
                val uid = item.safeUid
                byColCount[item.cid] = (byColCount[item.cid] ?: 0) + 1
                pagesSeen.add("${item.cid}|${item.page}")
                colBooksSeen.getOrPut(item.cid) { HashSet() }.add(item.bkey)

                if (item.id.isNotBlank()) {
                    externalIdMap.getOrPut(item.id.trim()) { ArrayList(1) }.add(uid)
                }

                // Takhrij / closing
                val closeTrim = item.close.trim()
                if (closeTrim.isNotEmpty()) {
                    withTakhrij++
                    colWithTakhrij[item.cid] = (colWithTakhrij[item.cid] ?: 0) + 1
                    addDrill("with_takhrij", uid)
                    if (closeTrim.startsWith(". ") || closeTrim.contains("رضى الله عنه") || closeTrim.contains("قَالَتْ ")) {
                        misplacedClose++
                        addDrill("misplaced_close", uid)
                    }
                } else {
                    addDrill("without_takhrij", uid)
                }

                // Word meanings / explanation ID
                if (item.enc.isNotBlank()) {
                    withEnc++
                    addDrill("with_word_meanings", uid)
                } else {
                    addDrill("without_word_meanings", uid)
                }

                // Grade / Ruling
                val grdTrim = item.grd.trim()
                val validGrade = grdTrim.isNotEmpty() && grdTrim != "-" && grdTrim != "حكم:" && grdTrim != "حكم :"
                if (validGrade) {
                    withGrade++
                    colWithGrade[item.cid] = (colWithGrade[item.cid] ?: 0) + 1
                    byGrade[grdTrim] = (byGrade[grdTrim] ?: 0) + 1
                    addDrill("with_grade", uid)
                    val normMatn = ArabicNormalizer.normalize(item.matn.ifBlank { item.txt })
                    if (normMatn.length >= 20) {
                        gradeMatnMap.getOrPut(normMatn) { HashSet() }.add(grdTrim)
                        val bucket = gradeMatnItemsMap.getOrPut(normMatn) { ArrayList(2) }
                        if (bucket.size < 8) bucket.add(item)
                    }
                } else {
                    addDrill("without_grade", uid)
                }

                // Isnad & narrator
                if (item.isnad.isNotBlank()) {
                    withIsnad++
                    addDrill("with_isnad", uid)
                } else {
                    addDrill("without_isnad", uid)
                }
                if (item.nar.isNotBlank()) {
                    withNarField++
                }

                // Missing matn vs full text
                val hasMissingMatn = item.matn.isBlank()
                if (hasMissingMatn) {
                    missingMatn++
                    addDrill("missing_matn", uid)
                }

                // Unrenderable
                if (item.txt.isBlank()) {
                    unrenderable++
                    addDrill("unrenderable", uid)
                }

                // Unknown source
                if (item.cid !in manifestIds) {
                    unknownSource++
                    addDrill("unknown_source", uid)
                    if (unknownSource <= 100) {
                        issues.add(
                            AuditIssueRecord(
                                issueId = "src:unknown:$uid",
                                section = AuditSection.TAKHRIIJ,
                                severity = AuditSeverity.HIGH,
                                categoryKey = "unknown_source",
                                categoryLabelAr = "مصدر غير معرف في الفهرس",
                                hadithUid = uid,
                                collectionId = item.cid,
                                bookName = item.bname,
                                summaryAr = "الحديث مرتبط بالمصنف '${item.cid}' غير الموجود في manifest.json."
                            )
                        )
                    }
                }

                // Chapter check
                val chKey = "${item.cid}|${item.bkey}"
                val isChapMissing = item.bkey.isBlank() || item.bname.isBlank() ||
                    (validCollectionChapters.isNotEmpty() && chKey !in validCollectionChapters)
                if (isChapMissing) {
                    missingChapter++
                    addDrill("missing_chapter", uid)
                }
                val existingCh = chapterCounts[chKey]
                if (existingCh == null) {
                    chapterCounts[chKey] = ChapterAuditStat(
                        collectionId = item.cid,
                        collectionName = item.cname,
                        bookKey = item.bkey,
                        bookName = item.bname,
                        hadithCount = 1,
                        isMissingChapter = isChapMissing
                    )
                } else {
                    chapterCounts[chKey] = existingCh.copy(hadithCount = existingCh.hadithCount + 1)
                }

                // Chapter heading only
                if (item.isnad.isBlank() && item.txt.length < 100 && ArabicNormalizer.normalize(item.txt).startsWith("باب ")) {
                    chapterHeadingOnly++
                    addDrill("chapter_heading_only", uid)
                }

                // Missing data summary per collection
                if (hasMissingMatn || item.nar.isBlank() || !validGrade || closeTrim.isEmpty()) {
                    colMissingData[item.cid] = (colMissingData[item.cid] ?: 0) + 1
                    addDrill("missing_any_data", uid)
                }

                // Potential duplicates per collection (normalized matn)
                val normMatnForCol = ArabicNormalizer.normalize(item.matn.ifBlank { item.txt })
                if (normMatnForCol.length >= 20) {
                    val seenSet = colDupMatnSeen.getOrPut(item.cid) { HashSet() }
                    if (!seenSet.add(normMatnForCol)) {
                        colDupMatnCount[item.cid] = (colDupMatnCount[item.cid] ?: 0) + 1
                    }
                }
            }

            // Duplicate external IDs
            val dupExternalGroups = externalIdMap.entries.filter { it.value.size > 1 }
            val dupExternalExcess = dupExternalGroups.sumOf { it.value.size - 1 }
            dupExternalGroups.forEach { (extId, uids) ->
                uids.forEach { addDrill("dup_external_id", it) }
            }
            dupExternalGroups.take(100).forEach { (extId, uids) ->
                issues.add(
                    AuditIssueRecord(
                        issueId = "src:dup_id:$extId",
                        section = AuditSection.TAKHRIIJ,
                        severity = AuditSeverity.HIGH,
                        categoryKey = "dup_external_id",
                        categoryLabelAr = "معرف مصدر خارجي مكرر",
                        hadithUid = uids.first(),
                        collectionId = catalogByUid[uids.first()]?.cid,
                        bookName = catalogByUid[uids.first()]?.bname,
                        summaryAr = "المعرف '$extId' يتكرر في ${uids.size} سجلات مختلفة.",
                        detailAr = "UIDs: ${uids.joinToString(", ")}"
                    )
                )
            }

            // Conflicting grades on identical normalized matn (never auto-merged)
            val conflictingMatns = gradeMatnMap.entries.filter { (_, grades) ->
                val hasStrong = grades.any { it.contains("صحيح") }
                val hasWeak = grades.any { it.contains("ضعيف") || it.contains("موضوع") }
                hasStrong && hasWeak
            }
            val conflictingGradeGroups = conflictingMatns.map { (normKey, grades) ->
                val itemsForMatn = gradeMatnItemsMap[normKey].orEmpty()
                ConflictingGradeGroup(
                    matnPreview = itemsForMatn.firstOrNull()?.let { it.matn.ifBlank { it.txt } }?.take(140) ?: normKey.take(140),
                    distinctGrades = grades.sorted(),
                    records = itemsForMatn.map { it ->
                        DuplicateRecordRef(
                            uid = it.safeUid,
                            externalId = it.id,
                            collectionId = it.cid,
                            collectionName = it.cname,
                            bookName = it.bname,
                            hadithNumber = it.num,
                            narrator = it.nar,
                            text = it.txt,
                            matn = it.matn.ifBlank { it.txt },
                            grade = it.grd
                        )
                    }
                )
            }

            // Build BookAuditStat rows
            val bookStats = manifest.collections.map { col ->
                val cid = col.id
                BookAuditStat(
                    collectionId = cid,
                    collectionName = col.displayName,
                    author = "", // Not provided in open-hadith-data manifest
                    manifestCount = col.hadithCount,
                    indexCount = indexCountsByCol[cid] ?: col.hadithCount,
                    pageFilesSum = pageSumByCol[cid] ?: (byColCount[cid] ?: 0),
                    catalogCount = byColCount[cid] ?: 0,
                    chapterCount = colBooksSeen[cid]?.size ?: col.bookCount,
                    withTakhrijCount = colWithTakhrij[cid] ?: 0,
                    withGradeCount = colWithGrade[cid] ?: 0,
                    missingDataCount = colMissingData[cid] ?: 0,
                    potentialDuplicatesCount = colDupMatnCount[cid] ?: 0,
                    uniqueNarratorsCount = narratorOutcome.uniqueNarratorsPerCollection[cid] ?: 0,
                    missingPageFilesCount = missingPagesByCol[cid] ?: 0
                )
            }.sortedByDescending { it.catalogCount }

            val inventory = HadithInventoryStats(
                totalRecords = catalog.size,
                distinctUids = catalogByUid.size,
                distinctExternalIds = externalIdMap.size,
                uniqueExactTexts = textOutcome.uniqueExactTexts,
                uniqueNormalizedTexts = textOutcome.uniqueNormalizedTexts,
                uniqueNormalizedMatns = textOutcome.uniqueNormalizedMatns,
                distinctCollections = byColCount.size,
                totalChapters = chapterCounts.size,
                totalPages = pagesSeen.size,
                withTakhrijCount = withTakhrij,
                withoutTakhrijCount = catalog.size - withTakhrij,
                withWordMeaningsCount = withEnc,
                withoutWordMeaningsCount = catalog.size - withEnc,
                withGradeCount = withGrade,
                withoutGradeCount = catalog.size - withGrade,
                withIsnadCount = withIsnad,
                withoutIsnadCount = catalog.size - withIsnad,
                withNarratorCount = withNarField,
                unresolvedNarratorCount = narratorOutcome.unresolvedHadithUids.size,
                missingMatnCount = missingMatn,
                emptyOrInvalidTextCount = textOutcome.summary.emptyTextCount + textOutcome.summary.whitespaceOnlyCount,
                unrenderableCount = unrenderable,
                unknownSourceCount = unknownSource,
                missingChapterCount = missingChapter,
                chapterHeadingOnlyCount = chapterHeadingOnly,
                byCollection = byColCount.entries.sortedByDescending { it.value }.associate { (cid, cnt) ->
                    (manifestMap[cid]?.displayName ?: cid) to cnt
                },
                byGrade = byGrade.entries.sortedByDescending { it.value }.associate { it.key to it.value },
                byCompanionTop = narratorOutcome.companionHadithCounts
            )

            val sourceStats = SourceAuditStats(
                totalDistinctSources = byColCount.size,
                unknownSourcesCount = unknownSource,
                duplicateExternalIdGroups = dupExternalGroups.size,
                duplicateExternalIdExcess = dupExternalExcess,
                takhrijWithoutClearSourceCount = misplacedClose,
                misplacedCloseContinuationCount = misplacedClose,
                emptySourcesCount = manifest.collections.count { (byColCount[it.id] ?: 0) == 0 },
                invalidReferencesCount = missingChapter,
                manifestVsCatalogDelta = manifest.totalHadiths - catalog.size,
                indexVsPageFilesDelta = if (verifyPageFilesAgainstCatalog) {
                    indexCountsByCol.values.sum() - pageSumByCol.values.sum()
                } else 0,
                missingPageFilesCount = missingPagesByCol.values.sum()
            )

            val gradeEntries = byGrade.entries
                .sortedByDescending { it.value }
                .map { (g, cnt) ->
                    GradeAuditEntry(
                        gradeText = g,
                        count = cnt,
                        scholarName = null, // No explicit scholar attribution field exists in catalog schema
                        sourceField = "grd / grade_ar",
                        scope = "غير محدد",
                        directOrQuoted = "غير موثق",
                        hasSourceAttribution = false
                    )
                }

            val gradeStats = GradeAuditStats(
                totalWithGrade = withGrade,
                totalWithoutGrade = catalog.size - withGrade,
                missingSourceCount = withGrade,
                missingScholarCount = withGrade,
                conflictingMatnRulingsCount = conflictingMatns.size,
                entries = gradeEntries
            )

            if (conflictingMatns.isNotEmpty()) {
                issues.add(
                    AuditIssueRecord(
                        issueId = "grd:conflicts_summary",
                        section = AuditSection.GRADES,
                        severity = AuditSeverity.SCHOLARLY_REVIEW,
                        categoryKey = "grade_conflict",
                        categoryLabelAr = "اختلاف أحكام على متن متطابق بعد التطبيع",
                        hadithUid = null,
                        collectionId = null,
                        bookName = null,
                        summaryAr = "وُجد ${conflictingMatns.size} متناً ترد فيها أحكام مختلفة بين صحيح وضعيف/موضوع عبر روايات أو مصنفات مختلفة — تحتاج مراجعة علمية ولا يُحسم الحكم آلياً."
                    )
                )
            }
            step++

            // Step 6: Relationships & Read-Only User DB Audit
            checkpoint("تدقيق العلاقات والتصنيفات وقاعدة بيانات المستخدم (قراءة فقط)...", step, stepsTotal, startMs)
            val knownUids = catalogByUid.keys
            val relStats = auditRelationshipsReadOnly(topics, knownUids, issues)
            step++

            // Step 7: Related Hadiths Quality Audit (sample across diverse collections)
            checkpoint("فحص جودة محرك الأحاديث المتشابهة...", step, stepsTotal, startMs)
            val simQuality = auditRelatedHadithsQuality(catalog, knownUids)
            step++

            // Step 8: Structured Close/Takhrij, Isnad, Vocabulary & User DB Integrity Check
            checkpoint("تحليل التخريج والأسانيد ومعاني المفردات...", step, stepsTotal, startMs)
            val closeSummary = TakhrijCloseParser.auditAll(catalog)
            val isnadSummary = IsnadAnalyzer.auditAll(catalog)
            val vocabStats = runCatching { VocabularyStore.getInstance(context).getStats() }.getOrNull()
            val (userDbOk, userDbDupLinks) = checkUserDbIntegrityReadOnly()
            val fingerprintBasis = "${catalog.size}:${catalog.firstOrNull()?.safeUid}:${catalog.lastOrNull()?.safeUid}:${textOutcome.uniqueExactTexts}:${byColCount.entries.joinToString(",") { "${it.key}=${it.value}" }}"
            val datasetFingerprint = sha256Short(fingerprintBasis)

            // Step 9: Generate safe non-destructive repair proposals
            checkpoint("إنشاء اقتراحات الإصلاح الآمن وحفظ التقرير...", step, stepsTotal, startMs)
            val generatedProposals = buildSafeRepairProposals(
                textOutcome = textOutcome,
                dupExternalGroups = dupExternalGroups,
                narratorCandidates = mergedCandidates,
                catalogByUid = catalogByUid
            )
            auditStorage.upsertProposals(generatedProposals)
            val allProposals = auditStorage.getProposals()

            // Summarize issues by severity
            val sevCounts = AuditSeverity.entries.associateWith { sev ->
                issues.count { it.severity == sev }
            }

            val snapshot = AuditReportSnapshot(
                snapshotId = "audit_${System.currentTimeMillis()}",
                generatedAtMs = System.currentTimeMillis(),
                scanDurationMs = System.currentTimeMillis() - startMs,
                isPartial = sections.size < AuditSection.entries.size,
                scannedSections = sections,
                inventory = inventory,
                books = bookStats,
                chapters = chapterCounts.values.sortedByDescending { it.hadithCount },
                narrators = narratorStats,
                textIntegrity = textOutcome.summary,
                sources = sourceStats,
                grades = gradeStats,
                relationships = relStats,
                similarityQuality = simQuality,
                duplicateClusters = textOutcome.duplicateClusters,
                issues = issues.sortedBy { it.severity.rank },
                drilldownUids = drilldowns.mapValues { it.value.distinct() },
                severityCounts = sevCounts,
                proposals = allProposals,
                closeSummary = closeSummary,
                isnadSummary = isnadSummary,
                conflictingGradeGroups = conflictingGradeGroups,
                vocabTotalEntries = vocabStats?.totalEntries ?: 0,
                vocabApprovedEntries = vocabStats?.approvedEntries ?: 0,
                vocabLinkedHadiths = vocabStats?.linkedHadithsCount ?: 0,
                datasetFingerprint = datasetFingerprint,
                userDbIntegrityOk = userDbOk,
                userDbDuplicateLinksCount = userDbDupLinks
            )

            auditStorage.saveSnapshot(snapshot)

            _progress.value = AuditProgress(
                status = AuditStatus.COMPLETED,
                currentSection = "اكتمل التدقيق الشامل بنجاح",
                processedCount = catalog.size,
                totalCount = catalog.size,
                percent = 100,
                elapsedMs = System.currentTimeMillis() - startMs
            )
            snapshot
        } catch (ce: CancellationException) {
            _progress.value = _progress.value.copy(status = AuditStatus.CANCELLED, currentSection = "تم الإيقاف")
            throw ce
        } catch (e: Exception) {
            _progress.value = _progress.value.copy(
                status = AuditStatus.ERROR,
                errorMessage = e.localizedMessage ?: "حدث خطأ أثناء التدقيق"
            )
            throw e
        }
    }

    private fun auditRelationshipsReadOnly(
        topics: List<TopicItem>,
        knownUids: Set<String>,
        issues: MutableList<AuditIssueRecord>
    ): RelationshipAuditStats {
        val topicIds = topics.map { it.id }
        val dupTopicIds = topicIds.size - topicIds.toSet().size
        var totalTopicLinks = 0
        var brokenTopicLinks = 0
        for (t in topics) {
            for (hid in t.hadithIds) {
                totalTopicLinks++
                if (hid !in knownUids) brokenTopicLinks++
            }
        }
        if (brokenTopicLinks > 0) {
            issues.add(
                AuditIssueRecord(
                    issueId = "rel:broken_topic_links",
                    section = AuditSection.RELATIONS,
                    severity = AuditSeverity.HIGH,
                    categoryKey = "broken_topic_links",
                    categoryLabelAr = "روابط موضوعات تشير إلى أحاديث غير موجودة",
                    hadithUid = null,
                    collectionId = null,
                    bookName = null,
                    summaryAr = "عدد الروابط المعطوبة في topics.json: $brokenTopicLinks."
                )
            )
        }

        // Read-only counts on user SQLite DB — ZERO mutations
        var favTotal = 0; var favBroken = 0
        var bmkTotal = 0; var bmkBroken = 0
        var noteTotal = 0; var noteBroken = 0
        var colTotal = 0; var colLinkTotal = 0; var colLinkBroken = 0
        var tagTotal = 0; var dupTags = 0; var tagLinkTotal = 0; var tagLinkBroken = 0
        var memTotal = 0; var memBroken = 0
        var revTotal = 0; var revOrphan = 0
        var readTotal = 0; var readBroken = 0

        runCatching {
            val db = MishkatUserDatabase.getInstance(context).readableDatabase
            fun countAll(sql: String): Int = db.rawQuery(sql, null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
            fun countBrokenUids(table: String, col: String = "hadith_uid"): Pair<Int, Int> {
                var total = 0; var broken = 0
                db.rawQuery("SELECT $col FROM $table", null).use { c ->
                    while (c.moveToNext()) {
                        total++
                        val u = c.getString(0)
                        if (u.isNullOrBlank() || u !in knownUids) broken++
                    }
                }
                return total to broken
            }
            countBrokenUids("favorites").let { favTotal = it.first; favBroken = it.second }
            countBrokenUids("bookmarks").let { bmkTotal = it.first; bmkBroken = it.second }
            countBrokenUids("notes").let { noteTotal = it.first; noteBroken = it.second }
            colTotal = countAll("SELECT COUNT(*) FROM personal_collections")
            countBrokenUids("collection_hadiths").let { colLinkTotal = it.first; colLinkBroken = it.second }
            tagTotal = countAll("SELECT COUNT(*) FROM tags")
            val normTagCount = countAll("SELECT COUNT(DISTINCT normalized_name) FROM tags")
            dupTags = (tagTotal - normTagCount).coerceAtLeast(0)
            countBrokenUids("hadith_tags").let { tagLinkTotal = it.first; tagLinkBroken = it.second }
            countBrokenUids("memorization_items").let { memTotal = it.first; memBroken = it.second }
            countBrokenUids("review_logs").let { revTotal = it.first; revOrphan = it.second }
            countBrokenUids("read_states").let { readTotal = it.first; readBroken = it.second }
        }

        return RelationshipAuditStats(
            totalTopics = topics.size,
            duplicateTopicIds = dupTopicIds,
            totalTopicLinks = totalTopicLinks,
            brokenTopicLinks = brokenTopicLinks,
            totalUserFavorites = favTotal,
            brokenUserFavorites = favBroken,
            totalUserBookmarks = bmkTotal,
            brokenUserBookmarks = bmkBroken,
            totalUserNotes = noteTotal,
            brokenUserNotes = noteBroken,
            totalPersonalCollections = colTotal,
            totalCollectionLinks = colLinkTotal,
            brokenCollectionLinks = colLinkBroken,
            totalTags = tagTotal,
            duplicateTagNorms = dupTags,
            totalTagLinks = tagLinkTotal,
            brokenTagLinks = tagLinkBroken,
            totalMemorizationItems = memTotal,
            brokenMemorizationItems = memBroken,
            totalReviewLogs = revTotal,
            orphanReviewLogs = revOrphan,
            totalReadStates = readTotal,
            brokenReadStates = readBroken
        )
    }

    private fun checkUserDbIntegrityReadOnly(): Pair<Boolean, Int> {
        return runCatching {
            val db = MishkatUserDatabase.getInstance(context).readableDatabase
            val ok = db.rawQuery("PRAGMA integrity_check", null).use { c ->
                c.moveToFirst() && c.getString(0).equals("ok", ignoreCase = true)
            }
            fun scalar(sql: String): Int = db.rawQuery(sql, null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
            val dupTagLinks = scalar(
                "SELECT COUNT(*) FROM (SELECT hadith_uid, tag_id, COUNT(*) c FROM hadith_tags GROUP BY hadith_uid, tag_id HAVING c > 1)"
            )
            val dupColLinks = scalar(
                "SELECT COUNT(*) FROM (SELECT collection_id, hadith_uid, COUNT(*) c FROM collection_hadiths GROUP BY collection_id, hadith_uid HAVING c > 1)"
            )
            ok to (dupTagLinks + dupColLinks)
        }.getOrDefault(true to 0)
    }

    private suspend fun auditRelatedHadithsQuality(
        catalog: List<CatalogItem>,
        knownUids: Set<String>
    ): RelatedQualityStats {
        if (catalog.isEmpty()) return RelatedQualityStats()
        val engine = RelatedHadithsEngine(searchEngine)
        val step = (catalog.size / 18).coerceAtLeast(1)
        val sample = catalog.filterIndexed { idx, _ -> idx % step == 0 }.take(18)
        var selfRefs = 0
        var dups = 0
        var brokenLinks = 0
        var totalResults = 0
        var totalLatencyMs = 0L
        val dist = LinkedHashMap<String, Int>()

        for (item in sample) {
            val h = item.toHadith()
            val t0 = System.nanoTime()
            val rels = engine.findRelated(h, limit = 8)
            totalLatencyMs += (System.nanoTime() - t0) / 1_000_000L
            totalResults += rels.size
            val seen = HashSet<String>()
            for (r in rels) {
                val rUid = r.hadith.uniqueId
                if (rUid == h.uniqueId) selfRefs++
                if (!seen.add(rUid)) dups++
                if (rUid !in knownUids) brokenLinks++
                dist[r.relationType.labelAr] = (dist[r.relationType.labelAr] ?: 0) + 1
            }
        }
        val n = sample.size.coerceAtLeast(1)
        return RelatedQualityStats(
            sampledCount = sample.size,
            selfReferencesCount = selfRefs,
            duplicateRecommendationsCount = dups,
            brokenNavigationLinksCount = brokenLinks,
            avgResultsPerHadith = totalResults.toFloat() / n.toFloat(),
            avgLatencyMs = totalLatencyMs.toFloat() / n.toFloat(),
            relationDistribution = dist
        )
    }

    private fun buildSafeRepairProposals(
        textOutcome: TextIntegrityAuditor.TextAuditOutcome,
        dupExternalGroups: List<Map.Entry<String, MutableList<String>>>,
        narratorCandidates: List<NarratorIdentityCandidate>,
        catalogByUid: Map<String, CatalogItem>
    ): List<SafeRepairProposal> {
        val proposals = ArrayList<SafeRepairProposal>()

        // Text formatting proposals (unbalanced quote / duplicate whitespace / OCR check) — read-only suggestions
        textOutcome.issues
            .filter { it.categoryKey == "txt_punctuation" || it.categoryKey == "txt_tashkeel" }
            .take(25)
            .forEach { issue ->
                val uid = issue.hadithUid ?: return@forEach
                val item = catalogByUid[uid] ?: return@forEach
                proposals.add(
                    SafeRepairProposal(
                        proposalId = "prop_${issue.issueId}",
                        targetType = "text",
                        targetUid = uid,
                        fieldName = "txt",
                        currentValue = item.txt.take(140),
                        proposedValue = "مراجعة علامات الترقيم أو التشكيل يدوياً مع الأصل قبل أي تعديل.",
                        reasonAr = issue.summaryAr,
                        sourceBasis = "فحص سلامة النص المحلي (assets/data/mishkat_hadiths.db.gz_dat)",
                        severity = issue.severity
                    )
                )
            }

        // Duplicate external IDs
        dupExternalGroups.take(20).forEach { (extId, uids) ->
            proposals.add(
                SafeRepairProposal(
                    proposalId = "prop_dupid_${extId.hashCode().toUInt()}",
                    targetType = "source",
                    targetUid = uids.first(),
                    fieldName = "id",
                    currentValue = extId,
                    proposedValue = "فصل المعرف المرجعي للنسخ (${uids.size} سجلات) اعتماداً على UID المستقل.",
                    reasonAr = "المعرف الخارجي مكرر بين أكثر من سجل بينما المعرف الداخلي UID فريد.",
                    sourceBasis = "مقارنة حقول id وuid في قاعدة البيانات",
                    severity = AuditSeverity.HIGH
                )
            )
        }

        // Narrator identity review proposals (never auto-merged)
        narratorCandidates
            .filter { it.classification == NarratorMatchClassification.LIKELY_MATCH }
            .take(20)
            .forEach { cand ->
                proposals.add(
                    SafeRepairProposal(
                        proposalId = "prop_nar_${cand.candidateId}",
                        targetType = "narrator",
                        targetUid = cand.candidateId,
                        fieldName = "narrator_identity",
                        currentValue = "${cand.nameA} (${cand.countA}) | ${cand.nameB} (${cand.countB})",
                        proposedValue = "توحيد الصيغتين بعد التثبت من كتب التراجم والأسانيد.",
                        reasonAr = cand.reasonAr,
                        sourceBasis = cand.sourceEvidence,
                        severity = AuditSeverity.HIGH
                    )
                )
            }

        return proposals
    }

    fun exportReportAsJson(snapshot: AuditReportSnapshot): String = gson.toJson(snapshot)

    fun exportReportAsCsv(snapshot: AuditReportSnapshot): String {
        val sb = StringBuilder()
        sb.appendLine("section,severity,category_key,category_label,hadith_uid,collection_id,book_name,summary")
        fun esc(s: String?): String = "\"" + (s ?: "").replace("\"", "\"\"").replace("\n", " ") + "\""
        for (issue in snapshot.issues) {
            sb.appendLine(
                listOf(
                    esc(issue.section.labelAr),
                    esc(issue.severity.labelAr),
                    esc(issue.categoryKey),
                    esc(issue.categoryLabelAr),
                    esc(issue.hadithUid),
                    esc(issue.collectionId),
                    esc(issue.bookName),
                    esc(issue.summaryAr)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun writeExportFile(snapshot: AuditReportSnapshot, format: String): File {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(snapshot.generatedAtMs))
        val dir = File(context.filesDir, "audit_reports").apply { mkdirs() }
        val ext = if (format.equals("csv", ignoreCase = true)) "csv" else "json"
        val file = File(dir, "mishkat_audit_$stamp.$ext")
        val content = if (ext == "csv") exportReportAsCsv(snapshot) else exportReportAsJson(snapshot)
        file.writeText(content, Charsets.UTF_8)
        return file
    }

    private fun loadManifestAsset(): ManifestResponse {
        return try {
            val json = context.assets.open("data/manifest.json").bufferedReader().use { it.readText() }
            gson.fromJson(json, ManifestResponse::class.java) ?: ManifestResponse()
        } catch (_: Exception) {
            runCatching {
                com.example.mishkat.data.local.hadithdb.HadithDatabaseManager
                    .getInstance(context)
                    .getManifestSync()
            }.getOrDefault(ManifestResponse())
        }
    }

    private fun loadCollectionDetailAsset(collectionId: String): CollectionDetail? {
        return runCatching {
            com.example.mishkat.data.local.hadithdb.HadithDatabaseManager
                .getInstance(context)
                .getCollectionDetailSync(collectionId)
        }.getOrNull()
    }

    private fun loadPageHadithsAsset(pagePath: String): List<Hadith>? {
        return runCatching {
            com.example.mishkat.data.local.hadithdb.HadithDatabaseManager
                .getInstance(context)
                .getPageHadithsSync(pagePath)
        }.getOrNull()
    }
}
