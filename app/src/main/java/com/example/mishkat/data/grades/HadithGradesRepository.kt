package com.example.mishkat.data.grades

import android.content.Context
import android.util.Log
import com.example.mishkat.data.model.Hadith
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.PushbackInputStream
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlin.math.roundToInt

/**
 * Standard authentication grade categories supported by Mishkat.
 */
enum class HadithGradeCategory(
    val key: String,
    val labelAr: String,
    val darkHex: Long,
    val lightHex: Long,
    val explanationAr: String
) {
    SAHIH(
        key = "صحيح",
        labelAr = "صحيح",
        darkHex = 0xFF10B981L,
        lightHex = 0xFF059669L,
        explanationAr = "حديث اتصل سنده بنقل العدل الضابط عن مثله إلى منتهاه، من غير شذوذ ولا علة قادحة. وهو من أعلى درجات القبول والاحتجاج."
    ),
    HASAN(
        key = "حسن",
        labelAr = "حسن",
        darkHex = 0xFF14B8A6L,
        lightHex = 0xFF0D9488L,
        explanationAr = "حديث اتصل سنده بنقل العدل الذي خف ضبطه قليلاً عن مثله من غير شذوذ ولا علة قادحة. وهو مقبول ومحتج به كالصحيح في العمل."
    ),
    DISPUTED(
        key = "مختلف فيه",
        labelAr = "مختلف فيه",
        darkHex = 0xFFF59E0BL,
        lightHex = 0xFFD97706L,
        explanationAr = "حديث تباينت فيه أحكام أئمة الحديث والنقد بين التصحيح والتحسين والتضعيف؛ فيُنظر فيه إلى مجموع أقوال أهل العلم والمُخرِّجين."
    ),
    WEAK(
        key = "ضعيف",
        labelAr = "ضعيف",
        darkHex = 0xFFF97316L,
        lightHex = 0xFFEA580CL,
        explanationAr = "حديث فقد شرطاً أو أكثر من شروط الحديث الصحيح أو الحسن، كالانقطاع في الإسناد أو ضعف أحد رواته، فلا يُحتج به في الأحكام."
    ),
    FABRICATED(
        key = "موضوع",
        labelAr = "موضوع",
        darkHex = 0xFFEF4444L,
        lightHex = 0xFFDC2626L,
        explanationAr = "حديث مكذوب ومختلق لا يصح نسبته إلى النبي ﷺ بحال، وقد نصّ أهل العلم على التحذير من روايته أو العمل به إلا على سبيل البيان والتحذير."
    );

    companion object {
        fun fromRawGrade(raw: String?): HadithGradeCategory? {
            val g = raw?.trim().orEmpty()
            if (g.isBlank()) return null
            return when {
                g.contains("موضوع") || g.contains("مكذوب") -> FABRICATED
                g.contains("مختلف") -> DISPUTED
                g.contains("ضعيف") || g.contains("منكر") -> WEAK
                g.contains("صحيح") -> SAHIH
                g.contains("حسن") -> HASAN
                else -> null
            }
        }
    }
}

data class HadithGradeEntry(
    val uid: String,
    val grade: String,
    val scholar: String,
    val category: HadithGradeCategory
) {
    val shortBadgeText: String
        get() = if (scholar.isNotBlank()) "${category.labelAr} • $scholar" else category.labelAr

    val copyShareLine: String
        get() = if (scholar.isNotBlank()) {
            "الدرجة: ${category.labelAr} — المُخرِّج: $scholar"
        } else {
            "الدرجة: ${category.labelAr}"
        }
}

data class EncyclopediaGradeStats(
    val total: Int = 0,
    val sahih: Int = 0,
    val hasan: Int = 0,
    val disputed: Int = 0,
    val weak: Int = 0,
    val fabricated: Int = 0,
    val isFromGradesFile: Boolean = false,
    val isPreviewFallback: Boolean = false,
    val isLoading: Boolean = false
) {
    val hasDisplayableGrades: Boolean get() = isFromGradesFile || isPreviewFallback
    val acceptedCount: Int get() = sahih + hasan
    val warningCount: Int get() = weak + fabricated

    val acceptedPercent: Int
        get() = if (total > 0) ((acceptedCount.toFloat() / total.toFloat()) * 100f).roundToInt().coerceIn(0, 100) else 0
    val disputedPercent: Int
        get() = if (total > 0) ((disputed.toFloat() / total.toFloat()) * 100f).roundToInt().coerceIn(0, 100) else 0
    val warningPercent: Int
        get() = if (total > 0) ((warningCount.toFloat() / total.toFloat()) * 100f).roundToInt().coerceIn(0, 100) else 0

    val acceptedFraction: Float
        get() = if (total > 0) (acceptedCount.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    val disputedFraction: Float
        get() = if (total > 0) (disputed.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    val warningFraction: Float
        get() = if (total > 0) (warningCount.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f

    companion object {
        fun formatNumber(value: Int): String = String.format(Locale.US, "%,d", value.coerceAtLeast(0))
    }
}

object HadithGradeFilters {
    const val ALL = "all"
    const val ACCEPTED = "accepted"
    const val WARNING = "warning"
    const val SAHIH = "صحيح"
    const val HASAN = "حسن"
    const val DISPUTED = "مختلف فيه"
    const val WEAK = "ضعيف"
    const val FABRICATED = "موضوع"

    val chipOptions: List<Pair<String, String>> = listOf(
        ALL to "الكل",
        SAHIH to "صحيح",
        HASAN to "حسن",
        WEAK to "ضعيف",
        DISPUTED to "مختلف فيه",
        FABRICATED to "موضوع"
    )

    fun labelForKey(key: String?): String = when (key) {
        null, "", ALL -> "الكل"
        ACCEPTED -> "صحيح + حسن"
        WARNING -> "ضعيف + موضوع"
        else -> key
    }

    fun matches(
        filterKey: String?,
        entry: HadithGradeEntry?,
        legacyGradeAr: String? = null
    ): Boolean {
        val f = filterKey?.trim().orEmpty()
        if (f.isEmpty() || f == ALL) return true
        val cat = entry?.category ?: HadithGradeCategory.fromRawGrade(legacyGradeAr)
        if (cat == null) return false
        return when (f) {
            ACCEPTED -> cat == HadithGradeCategory.SAHIH || cat == HadithGradeCategory.HASAN
            WARNING -> cat == HadithGradeCategory.WEAK || cat == HadithGradeCategory.FABRICATED
            SAHIH -> cat == HadithGradeCategory.SAHIH
            HASAN -> cat == HadithGradeCategory.HASAN
            DISPUTED -> cat == HadithGradeCategory.DISPUTED
            WEAK -> cat == HadithGradeCategory.WEAK
            FABRICATED -> cat == HadithGradeCategory.FABRICATED
            else -> entry?.grade?.contains(f) == true || legacyGradeAr?.contains(f) == true
        }
    }
}

/**
 * Production-first loader for `assets/data/hadith_grades.jsonl.gz` (JSONL: `uid`, `grade`, `scholar`).
 *
 * 1. Always searches `data/hadith_grades.jsonl.gz` first (plus AGP-stripped `data/hadith_grades.jsonl`).
 *    When present, decompresses on [Dispatchers.IO], parses all real entries, and 100% ignores any
 *    preview fallback data.
 * 2. ONLY when the asset file is missing (`FileNotFoundException`), enables an in-memory deterministic
 *    Smart Fallback Preview Mode so badges, warning banners, grade filters, and encyclopedia stats can
 *    be visually previewed and tested prior to bundling the real asset from GitHub.
 */
class HadithGradesRepository internal constructor(
    private val context: Context,
    private val assetStreamProvider: ((String) -> InputStream)? = null
) {
    constructor(context: Context) : this(context, null)

    private sealed interface AssetOpenResult {
        data class Found(val path: String, val stream: InputStream) : AssetOpenResult
        data object NotFound : AssetOpenResult
        data class Error(val cause: Throwable) : AssetOpenResult
    }

    private val loadMutex = Mutex()
    private var loadedOnce = false

    private val _gradesMapFlow = MutableStateFlow<Map<String, HadithGradeEntry>>(emptyMap())
    val gradesMapFlow: StateFlow<Map<String, HadithGradeEntry>> = _gradesMapFlow.asStateFlow()

    private val _hasGradesAssetFlow = MutableStateFlow(false)
    val hasGradesAssetFlow: StateFlow<Boolean> = _hasGradesAssetFlow.asStateFlow()

    private val _isPreviewFallbackFlow = MutableStateFlow(false)
    val isPreviewFallbackFlow: StateFlow<Boolean> = _isPreviewFallbackFlow.asStateFlow()

    private val _assetMissingFlow = MutableStateFlow(false)
    val assetMissingFlow: StateFlow<Boolean> = _assetMissingFlow.asStateFlow()

    private val _isLoadedFlow = MutableStateFlow(false)
    val isLoadedFlow: StateFlow<Boolean> = _isLoadedFlow.asStateFlow()

    private val _statsFlow = MutableStateFlow(EncyclopediaGradeStats(isLoading = true))
    val statsFlow: StateFlow<EncyclopediaGradeStats> = _statsFlow.asStateFlow()

    private fun openGradesAssetStream(): AssetOpenResult {
        val candidatePaths = listOf(
            "data/hadith_grades.jsonl.gz",
            "data/hadith_grades.jsonl",
            "hadith_grades.jsonl.gz",
            "hadith_grades.jsonl"
        )
        var lastError: Throwable? = null
        for (path in candidatePaths) {
            try {
                val raw = assetStreamProvider?.invoke(path) ?: context.assets.open(path)
                val buffered = BufferedInputStream(raw, 65536)
                val pushback = PushbackInputStream(buffered, 2)
                val magic = ByteArray(2)
                val read = pushback.read(magic)
                if (read > 0) {
                    pushback.unread(magic, 0, read)
                }
                val stream = if (read == 2 && magic[0] == 0x1f.toByte() && magic[1] == 0x8b.toByte()) {
                    GZIPInputStream(pushback, 65536)
                } else {
                    pushback
                }
                return AssetOpenResult.Found(path = path, stream = stream)
            } catch (_: java.io.FileNotFoundException) {
                // Keep searching next candidate path
            } catch (t: Throwable) {
                lastError = t
            }
        }
        return if (lastError != null) AssetOpenResult.Error(lastError) else AssetOpenResult.NotFound
    }

    suspend fun loadAsync(
        force: Boolean = false,
        previewSeedUids: Collection<String> = emptyList()
    ) = withContext(Dispatchers.IO) {
        loadMutex.withLock {
            if (loadedOnce && !force) {
                if (_assetMissingFlow.value && !_hasGradesAssetFlow.value && previewSeedUids.isNotEmpty()) {
                    applyPreviewFallbackLocked(previewSeedUids)
                }
                return@withLock
            }
            _statsFlow.value = _statsFlow.value.copy(isLoading = true)
            try {
                when (val result = openGradesAssetStream()) {
                    is AssetOpenResult.Found -> {
                        val parsedMap = parseGradesStream(result.stream)
                        applyRealGradesLocked(parsedMap, sourceLabel = result.path)
                    }
                    is AssetOpenResult.NotFound -> {
                        _hasGradesAssetFlow.value = false
                        _assetMissingFlow.value = true
                        if (previewSeedUids.isNotEmpty()) {
                            applyPreviewFallbackLocked(previewSeedUids)
                        } else {
                            _isPreviewFallbackFlow.value = false
                            _gradesMapFlow.value = emptyMap()
                            _statsFlow.value = EncyclopediaGradeStats(
                                isFromGradesFile = false,
                                isPreviewFallback = false,
                                isLoading = false
                            )
                        }
                        loadedOnce = true
                        _isLoadedFlow.value = true
                        Log.w("HadithGradesRepo", "assets/data/hadith_grades.jsonl.gz not found (FileNotFoundException); Smart Fallback Preview Mode armed.")
                    }
                    is AssetOpenResult.Error -> {
                        Log.e("HadithGradesRepo", "Failed to open existing hadith_grades asset", result.cause)
                        _hasGradesAssetFlow.value = false
                        _assetMissingFlow.value = false
                        _isPreviewFallbackFlow.value = false
                        _gradesMapFlow.value = emptyMap()
                        _statsFlow.value = EncyclopediaGradeStats(isFromGradesFile = false, isLoading = false)
                        loadedOnce = true
                        _isLoadedFlow.value = true
                    }
                }
            } catch (e: Exception) {
                Log.e("HadithGradesRepo", "Failed to parse hadith_grades.jsonl.gz", e)
                _hasGradesAssetFlow.value = false
                _assetMissingFlow.value = false
                _isPreviewFallbackFlow.value = false
                _gradesMapFlow.value = emptyMap()
                _statsFlow.value = EncyclopediaGradeStats(isFromGradesFile = false, isLoading = false)
                loadedOnce = true
                _isLoadedFlow.value = true
            }
        }
    }

    /**
     * Populates deterministic in-memory preview grades ONLY if the real
     * `assets/data/hadith_grades.jsonl.gz` asset threw `FileNotFoundException`.
     * Completely ignored (no-op) whenever the real asset file is loaded.
     */
    suspend fun populatePreviewFallbackIfMissing(uids: Collection<String>) = withContext(Dispatchers.IO) {
        if (uids.isEmpty()) return@withContext
        loadMutex.withLock {
            if (_hasGradesAssetFlow.value || !_assetMissingFlow.value) return@withLock
            if (_isPreviewFallbackFlow.value && _gradesMapFlow.value.size >= uids.size) return@withLock
            applyPreviewFallbackLocked(uids)
        }
    }

    /**
     * Directly loads a real JSONL/GZIP stream (used by tests to verify production precedence).
     */
    internal suspend fun loadFromStreamForTest(inputStream: InputStream) = withContext(Dispatchers.IO) {
        loadMutex.withLock {
            val buffered = BufferedInputStream(inputStream, 65536)
            val pushback = PushbackInputStream(buffered, 2)
            val magic = ByteArray(2)
            val read = pushback.read(magic)
            if (read > 0) pushback.unread(magic, 0, read)
            val decoded = if (read == 2 && magic[0] == 0x1f.toByte() && magic[1] == 0x8b.toByte()) {
                GZIPInputStream(pushback, 65536)
            } else {
                pushback
            }
            val parsedMap = parseGradesStream(decoded)
            applyRealGradesLocked(parsedMap, sourceLabel = "test-stream")
        }
    }

    private fun parseGradesStream(stream: InputStream): Map<String, HadithGradeEntry> {
        val parsedMap = HashMap<String, HadithGradeEntry>(50_000)
        stream.use { input ->
            BufferedReader(InputStreamReader(input, Charsets.UTF_8), 65536).useLines { lines ->
                for (line in lines) {
                    val entry = parseJsonLine(line) ?: continue
                    parsedMap[entry.uid] = entry
                }
            }
        }
        return parsedMap
    }

    private fun applyRealGradesLocked(parsedMap: Map<String, HadithGradeEntry>, sourceLabel: String) {
        _hasGradesAssetFlow.value = parsedMap.isNotEmpty()
        _assetMissingFlow.value = false
        _isPreviewFallbackFlow.value = false
        _gradesMapFlow.value = parsedMap
        _statsFlow.value = computeStatsFromEntries(
            entries = parsedMap.values,
            isFromGradesFile = parsedMap.isNotEmpty(),
            isPreviewFallback = false
        )
        loadedOnce = true
        _isLoadedFlow.value = true
        Log.i("HadithGradesRepo", "Loaded ${parsedMap.size} real hadith grade entries from $sourceLabel.")
    }

    private fun applyPreviewFallbackLocked(uids: Collection<String>) {
        if (_hasGradesAssetFlow.value) return
        val previewMap = generatePreviewGradesMap(uids)
        _isPreviewFallbackFlow.value = previewMap.isNotEmpty()
        _gradesMapFlow.value = previewMap
        _statsFlow.value = computeStatsFromEntries(
            entries = previewMap.values,
            isFromGradesFile = false,
            isPreviewFallback = previewMap.isNotEmpty()
        )
        Log.i("HadithGradesRepo", "Smart Fallback Preview Mode active with ${previewMap.size} in-memory entries.")
    }

    fun getEntryForHadith(hadith: Hadith): HadithGradeEntry? {
        val map = _gradesMapFlow.value
        if (map.isEmpty()) return null
        return map[hadith.uniqueId] ?: hadith.uid?.let { map[it] } ?: hadith.id?.let { map[it] }
    }

    companion object {
        private val SAHIH_SCHOLARS = listOf("الألباني", "الترمذي", "ابن حبان", "الحاكم")
        private val HASAN_SCHOLARS = listOf("الترمذي", "الألباني", "ابن حجر")
        private val DISPUTED_SCHOLARS = listOf("أحمد", "الدارقطني", "الذهبي")
        private val WEAK_SCHOLARS = listOf("الألباني", "أبو داود", "النسائي")
        private val FABRICATED_SCHOLARS = listOf("ابن الجوزي", "الذهبي", "السيوطي")

        internal fun parseJsonLine(rawLine: String): HadithGradeEntry? {
            val line = rawLine.trim()
            if (line.isEmpty() || !line.startsWith('{')) return null
            return runCatching {
                val obj = JSONObject(line)
                val uid = obj.optString("uid", "").trim()
                val rawGrade = obj.optString("grade", "").trim()
                val scholar = obj.optString("scholar", "").trim()
                if (uid.isBlank() || rawGrade.isBlank()) return null
                val category = HadithGradeCategory.fromRawGrade(rawGrade) ?: return null
                HadithGradeEntry(
                    uid = uid,
                    grade = rawGrade,
                    scholar = scholar,
                    category = category
                )
            }.getOrNull()
        }

        /**
         * Deterministically generates realistic preview grades ONLY when `hadith_grades.jsonl.gz`
         * is absent (`FileNotFoundException`) so every grade badge, warning banner, filter chip,
         * and stats bar can be inspected in preview builds.
         */
        fun generatePreviewGradesMap(uids: Collection<String>): Map<String, HadithGradeEntry> {
            if (uids.isEmpty()) return emptyMap()
            val result = HashMap<String, HadithGradeEntry>(uids.size)
            for (rawUid in uids) {
                val uid = rawUid.trim()
                if (uid.isEmpty()) continue
                result[uid] = buildDeterministicPreviewEntry(uid)
            }
            return result
        }

        private fun buildDeterministicPreviewEntry(uid: String): HadithGradeEntry {
            val hash = stablePositiveHash(uid)
            val bucket = hash % 100
            val scholarPick = (hash / 100) % 3
            val lower = uid.lowercase(Locale.ROOT)
            return when {
                lower.startsWith("bukhari:") || lower.startsWith("bukhari_") -> HadithGradeEntry(
                    uid = uid,
                    grade = "صحيح",
                    scholar = if (bucket % 3 == 0) "متفق عليه" else "البخاري",
                    category = HadithGradeCategory.SAHIH
                )
                lower.startsWith("muslim:") || lower.startsWith("muslim_") -> HadithGradeEntry(
                    uid = uid,
                    grade = "صحيح",
                    scholar = if (bucket % 3 == 0) "متفق عليه" else "مسلم",
                    category = HadithGradeCategory.SAHIH
                )
                bucket < 50 -> HadithGradeEntry(
                    uid = uid,
                    grade = "صحيح",
                    scholar = SAHIH_SCHOLARS[scholarPick % SAHIH_SCHOLARS.size],
                    category = HadithGradeCategory.SAHIH
                )
                bucket < 70 -> HadithGradeEntry(
                    uid = uid,
                    grade = "حسن",
                    scholar = HASAN_SCHOLARS[scholarPick % HASAN_SCHOLARS.size],
                    category = HadithGradeCategory.HASAN
                )
                bucket < 82 -> HadithGradeEntry(
                    uid = uid,
                    grade = "مختلف فيه",
                    scholar = DISPUTED_SCHOLARS[scholarPick % DISPUTED_SCHOLARS.size],
                    category = HadithGradeCategory.DISPUTED
                )
                bucket < 94 -> HadithGradeEntry(
                    uid = uid,
                    grade = "ضعيف",
                    scholar = WEAK_SCHOLARS[scholarPick % WEAK_SCHOLARS.size],
                    category = HadithGradeCategory.WEAK
                )
                else -> HadithGradeEntry(
                    uid = uid,
                    grade = "موضوع",
                    scholar = FABRICATED_SCHOLARS[scholarPick % FABRICATED_SCHOLARS.size],
                    category = HadithGradeCategory.FABRICATED
                )
            }
        }

        private fun stablePositiveHash(input: String): Int {
            var h = 2166136261L.toInt()
            for (ch in input) {
                h = h xor ch.code
                h *= 16777619
            }
            return h and 0x7FFFFFFF
        }

        fun computeStatsFromEntries(
            entries: Collection<HadithGradeEntry>,
            isFromGradesFile: Boolean,
            isPreviewFallback: Boolean = false
        ): EncyclopediaGradeStats {
            var sahih = 0
            var hasan = 0
            var disputed = 0
            var weak = 0
            var fabricated = 0
            for (e in entries) {
                when (e.category) {
                    HadithGradeCategory.SAHIH -> sahih++
                    HadithGradeCategory.HASAN -> hasan++
                    HadithGradeCategory.DISPUTED -> disputed++
                    HadithGradeCategory.WEAK -> weak++
                    HadithGradeCategory.FABRICATED -> fabricated++
                }
            }
            return EncyclopediaGradeStats(
                total = entries.size,
                sahih = sahih,
                hasan = hasan,
                disputed = disputed,
                weak = weak,
                fabricated = fabricated,
                isFromGradesFile = isFromGradesFile,
                isPreviewFallback = isPreviewFallback,
                isLoading = false
            )
        }
    }
}
