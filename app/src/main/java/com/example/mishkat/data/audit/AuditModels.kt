package com.example.mishkat.data.audit

import androidx.compose.runtime.Immutable

enum class AuditSeverity(val labelAr: String, val rank: Int) {
    CRITICAL("حرجة", 0),
    HIGH("عالية", 1),
    MEDIUM("متوسطة", 2),
    LOW("منخفضة", 3),
    SCHOLARLY_REVIEW("للمراجعة العلمية", 4)
}

enum class AuditSection(val key: String, val labelAr: String) {
    SUMMARY("summary", "الملخص"),
    HADITHS("hadiths", "الأحاديث"),
    NARRATORS("narrators", "الرواة"),
    BOOKS("books", "الكتب والأبواب"),
    ISNADS("isnads", "الأسانيد"),
    TAKHRIIJ("takhrij", "التخريج والمصادر"),
    VOCABULARY("vocab", "معاني المفردات"),
    GRADES("grades", "الأحكام"),
    DUPLICATES("duplicates", "التكرارات"),
    TEXTS("texts", "أخطاء النصوص"),
    RELATIONS("relations", "العلاقات"),
    SIMILARITY("similarity", "الأحاديث المتشابهة"),
    REPAIRS("repairs", "الإصلاح الآمن"),
    HISTORY("history", "تاريخ الفحوصات")
}

enum class AuditStatus {
    IDLE,
    RUNNING,
    PAUSED,
    COMPLETED,
    CANCELLED,
    ERROR
}

@Immutable
data class AuditProgress(
    val status: AuditStatus = AuditStatus.IDLE,
    val currentSection: String = "",
    val processedCount: Int = 0,
    val totalCount: Int = 0,
    val percent: Int = 0,
    val elapsedMs: Long = 0L,
    val errorMessage: String? = null
)

enum class DuplicateLevel(val labelAr: String) {
    EXACT_TEXT("تطابق حرفي"),
    NORMALIZED_TEXT("تطابق بعد التطبيع"),
    IDENTICAL_MATN_DIFF_ISNAD("تطابق المتن مع اختلاف الإسناد"),
    CROSS_COLLECTION_DUPLICATE("تطابق نصي بين مصنفات مختلفة"),
    IMPORT_SUSPECT_DUPLICATE("تكرار استيراد محتمل (نفس المصنف والرقم)"),
    SIMILAR_MATN("تشابه نصي / رواية أخرى")
}

@Immutable
data class DuplicateRecordRef(
    val uid: String,
    val externalId: String,
    val collectionId: String,
    val collectionName: String,
    val bookName: String,
    val hadithNumber: String,
    val narrator: String,
    val text: String,
    val matn: String,
    val grade: String
)

@Immutable
data class DuplicateCluster(
    val clusterId: String,
    val level: DuplicateLevel,
    val signatureKey: String,
    val records: List<DuplicateRecordRef>,
    val diffTokensA: List<String> = emptyList(),
    val diffTokensB: List<String> = emptyList(),
    val similarityPercent: Int = 100
)

enum class NarratorMatchClassification(val labelAr: String, val severity: AuditSeverity) {
    PROVEN_MATCH("تطابق مثبت", AuditSeverity.MEDIUM),
    LIKELY_MATCH("تطابق مرجح يحتاج مراجعة", AuditSeverity.HIGH),
    NAME_SIMILARITY_ONLY("تشابه اسمي فقط", AuditSeverity.SCHOLARLY_REVIEW),
    DIFFERENT_NARRATORS("راويان مختلفان", AuditSeverity.LOW),
    UNRESOLVED("هوية غير محسومة", AuditSeverity.SCHOLARLY_REVIEW)
}

@Immutable
data class NarratorProfileStat(
    val canonicalId: String,
    val canonicalName: String,
    val roleGuess: String, // "صحابي" | "تابعي" | "غير محدد"
    val linkedHadithCount: Int,
    val isnadMentionCount: Int,
    val collections: List<String>,
    val rawVariants: List<String>,
    val hasTranslation: Boolean = false,
    val hasMissingData: Boolean = false
)

@Immutable
data class NarratorIdentityCandidate(
    val candidateId: String,
    val nameA: String,
    val nameB: String,
    val countA: Int,
    val countB: Int,
    val classification: NarratorMatchClassification,
    val similarityPercent: Int,
    val reasonAr: String,
    val sourceEvidence: String,
    val status: String = "pending" // pending | approved | rejected | deferred
)

@Immutable
data class BookAuditStat(
    val collectionId: String,
    val collectionName: String,
    val author: String, // empty when not provided in source
    val manifestCount: Int,
    val indexCount: Int,
    val pageFilesSum: Int,
    val catalogCount: Int,
    val chapterCount: Int,
    val withTakhrijCount: Int,
    val withGradeCount: Int,
    val missingDataCount: Int,
    val potentialDuplicatesCount: Int,
    val uniqueNarratorsCount: Int,
    val missingPageFilesCount: Int
)

@Immutable
data class ChapterAuditStat(
    val collectionId: String,
    val collectionName: String,
    val bookKey: String,
    val bookName: String,
    val hadithCount: Int,
    val isMissingChapter: Boolean = false
)

@Immutable
data class HadithInventoryStats(
    val totalRecords: Int = 0,
    val distinctUids: Int = 0,
    val distinctExternalIds: Int = 0,
    val uniqueExactTexts: Int = 0,
    val uniqueNormalizedTexts: Int = 0,
    val uniqueNormalizedMatns: Int = 0,
    val distinctCollections: Int = 0,
    val totalChapters: Int = 0,
    val totalPages: Int = 0,
    val withTakhrijCount: Int = 0,
    val withoutTakhrijCount: Int = 0,
    val withWordMeaningsCount: Int = 0,
    val withoutWordMeaningsCount: Int = 0,
    val withGradeCount: Int = 0,
    val withoutGradeCount: Int = 0,
    val withIsnadCount: Int = 0,
    val withoutIsnadCount: Int = 0,
    val withNarratorCount: Int = 0,
    val unresolvedNarratorCount: Int = 0,
    val missingMatnCount: Int = 0,
    val emptyOrInvalidTextCount: Int = 0,
    val unrenderableCount: Int = 0,
    val unknownSourceCount: Int = 0,
    val missingChapterCount: Int = 0,
    val chapterHeadingOnlyCount: Int = 0,
    val byCollection: Map<String, Int> = emptyMap(),
    val byGrade: Map<String, Int> = emptyMap(),
    val byCompanionTop: Map<String, Int> = emptyMap()
)

@Immutable
data class NarratorAuditStats(
    val uniqueCanonicalNarrators: Int = 0,
    val totalRawNameStrings: Int = 0,
    val totalIsnadMentions: Int = 0,
    val totalLinkedHadithRecords: Int = 0,
    val uniqueNarratorsByCollection: Map<String, Int> = emptyMap(),
    val companionCount: Int = 0,
    val tabiiCount: Int = 0,
    val unresolvedRoleCount: Int = 0,
    val withTranslationCount: Int = 0,
    val withoutTranslationCount: Int = 0,
    val duplicateRawNameVariantGroups: Int = 0,
    val unidentifiableMentionsCount: Int = 0,
    val orphanNarratorsCount: Int = 0,
    val missingDataCount: Int = 0,
    val topNarrators: List<NarratorProfileStat> = emptyList(),
    val candidates: List<NarratorIdentityCandidate> = emptyList()
)

@Immutable
data class TextIntegritySummary(
    val emptyTextCount: Int = 0,
    val whitespaceOnlyCount: Int = 0,
    val truncatedOrShortCount: Int = 0,
    val garbledArabicCount: Int = 0,
    val unicodeEncodingIssuesCount: Int = 0,
    val ocrSuspectedCount: Int = 0,
    val tashkeelAnomalyCount: Int = 0,
    val abnormalPunctuationCount: Int = 0,
    val repeatedWordsCount: Int = 0,
    val truncatedStartCount: Int = 0,
    val truncatedEndCount: Int = 0,
    val takhrijOverlapCount: Int = 0,
    val footnoteOrEditorOverlapCount: Int = 0,
    val chapterTitleOverlapCount: Int = 0,
    val sourceMismatchCount: Int = 0
)

@Immutable
data class GradeAuditEntry(
    val gradeText: String,
    val count: Int,
    val scholarName: String?, // explicitly null when source does not attribute scholar
    val sourceField: String,
    val scope: String, // "متن" | "إسناد" | "غير محدد"
    val directOrQuoted: String, // "مباشر" | "منقول" | "غير موثق"
    val hasSourceAttribution: Boolean
)

@Immutable
data class GradeAuditStats(
    val totalWithGrade: Int = 0,
    val totalWithoutGrade: Int = 0,
    val missingSourceCount: Int = 0,
    val missingScholarCount: Int = 0,
    val conflictingMatnRulingsCount: Int = 0,
    val entries: List<GradeAuditEntry> = emptyList()
)

@Immutable
data class SourceAuditStats(
    val totalDistinctSources: Int = 0,
    val unknownSourcesCount: Int = 0,
    val duplicateExternalIdGroups: Int = 0,
    val duplicateExternalIdExcess: Int = 0,
    val takhrijWithoutClearSourceCount: Int = 0,
    val misplacedCloseContinuationCount: Int = 0,
    val emptySourcesCount: Int = 0,
    val invalidReferencesCount: Int = 0,
    val manifestVsCatalogDelta: Int = 0,
    val indexVsPageFilesDelta: Int = 0,
    val missingPageFilesCount: Int = 0
)

@Immutable
data class RelationshipAuditStats(
    val totalTopics: Int = 0,
    val duplicateTopicIds: Int = 0,
    val totalTopicLinks: Int = 0,
    val brokenTopicLinks: Int = 0,
    val totalUserFavorites: Int = 0,
    val brokenUserFavorites: Int = 0,
    val totalUserBookmarks: Int = 0,
    val brokenUserBookmarks: Int = 0,
    val totalUserNotes: Int = 0,
    val brokenUserNotes: Int = 0,
    val totalPersonalCollections: Int = 0,
    val totalCollectionLinks: Int = 0,
    val brokenCollectionLinks: Int = 0,
    val totalTags: Int = 0,
    val duplicateTagNorms: Int = 0,
    val totalTagLinks: Int = 0,
    val brokenTagLinks: Int = 0,
    val totalMemorizationItems: Int = 0,
    val brokenMemorizationItems: Int = 0,
    val totalReviewLogs: Int = 0,
    val orphanReviewLogs: Int = 0,
    val totalReadStates: Int = 0,
    val brokenReadStates: Int = 0
)

@Immutable
data class RelatedQualityStats(
    val sampledCount: Int = 0,
    val selfReferencesCount: Int = 0,
    val duplicateRecommendationsCount: Int = 0,
    val brokenNavigationLinksCount: Int = 0,
    val avgResultsPerHadith: Float = 0f,
    val avgLatencyMs: Float = 0f,
    val relationDistribution: Map<String, Int> = emptyMap(),
    val evaluationNoteAr: String = "لم تُضف أحكام مرجعية بشرية مستقلة لحساب Precision/Recall الكلي على كامل 47,159 حديثاً."
)

@Immutable
data class AuditIssueRecord(
    val issueId: String,
    val section: AuditSection,
    val severity: AuditSeverity,
    val categoryKey: String,
    val categoryLabelAr: String,
    val hadithUid: String?,
    val collectionId: String?,
    val bookName: String?,
    val summaryAr: String,
    val detailAr: String = "",
    val confidenceLevel: IssueConfidenceLevel = IssueConfidenceLevel.MEDIUM_SUSPICION,
    val evidenceAr: String = ""
)

@Immutable
data class SafeRepairProposal(
    val proposalId: String,
    val targetType: String, // "narrator" | "text" | "source" | "grade" | "relation"
    val targetUid: String,
    val fieldName: String,
    val currentValue: String,
    val proposedValue: String,
    val reasonAr: String,
    val sourceBasis: String,
    val severity: AuditSeverity,
    val status: String = "new", // new | in_review | pending | approved | rejected | reverted
    val originalHash: String = "",
    val hasConflict: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Immutable
data class AuditHistoryEntry(
    val entryId: String,
    val action: String,
    val targetId: String,
    val previousValue: String,
    val newValue: String,
    val timestamp: Long
)

@Immutable
data class AuditReportSnapshot(
    val snapshotId: String,
    val generatedAtMs: Long,
    val scanDurationMs: Long,
    val isPartial: Boolean,
    val scannedSections: List<AuditSection>,
    val inventory: HadithInventoryStats = HadithInventoryStats(),
    val books: List<BookAuditStat> = emptyList(),
    val chapters: List<ChapterAuditStat> = emptyList(),
    val narrators: NarratorAuditStats = NarratorAuditStats(),
    val textIntegrity: TextIntegritySummary = TextIntegritySummary(),
    val sources: SourceAuditStats = SourceAuditStats(),
    val grades: GradeAuditStats = GradeAuditStats(),
    val relationships: RelationshipAuditStats = RelationshipAuditStats(),
    val similarityQuality: RelatedQualityStats = RelatedQualityStats(),
    val duplicateClusters: List<DuplicateCluster> = emptyList(),
    val issues: List<AuditIssueRecord> = emptyList(),
    val drilldownUids: Map<String, List<String>> = emptyMap(),
    val severityCounts: Map<AuditSeverity, Int> = emptyMap(),
    val proposals: List<SafeRepairProposal> = emptyList(),
    val closeSummary: CloseAuditSummary = CloseAuditSummary(),
    val isnadSummary: IsnadAuditSummary = IsnadAuditSummary(),
    val conflictingGradeGroups: List<ConflictingGradeGroup> = emptyList(),
    val vocabTotalEntries: Int = 0,
    val vocabApprovedEntries: Int = 0,
    val vocabLinkedHadiths: Int = 0,
    val datasetFingerprint: String = "",
    val userDbIntegrityOk: Boolean = true,
    val userDbDuplicateLinksCount: Int = 0
)

@Immutable
data class AuditDiffSummary(
    val previousSnapshotId: String,
    val previousTimestampMs: Long,
    val totalRecordsDelta: Int,
    val issuesDelta: Int,
    val criticalDelta: Int,
    val highDelta: Int,
    val uniqueNarratorsDelta: Int,
    val duplicateClustersDelta: Int,
    val datasetChanged: Boolean = false,
    val qualityTrendAr: String = "مستقرة"
)
