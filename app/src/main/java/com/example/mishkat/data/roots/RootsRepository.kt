package com.example.mishkat.data.roots

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Single source of truth for all table and column names expected in `app/src/main/assets/roots.db`.
 * Edit these constants here if any table or column name differs in the real database.
 */
object RootsSchema {
    const val ASSET_NAME = "roots.db"
    const val DB_NAME = "roots.db"
    const val TMP_DB_NAME = "roots.db.tmp"

    // Table: explanations
    const val TABLE_EXPLANATIONS = "explanations"
    const val COL_EXP_ROOT_KEY = "root_key"
    const val COL_EXP_BOOK = "book"
    const val COL_EXP_NOTE = "note"
    const val COL_EXP_TEXT = "text"

    // Table: hadith_index
    const val TABLE_HADITH_INDEX = "hadith_index"
    const val COL_HI_HID = "hid"
    const val COL_HI_UID = "uid"

    // Table: terms
    const val TABLE_TERMS = "terms"
    const val COL_TERMS_TERM_ID = "term_id"
    const val COL_TERMS_TERM = "term"
    const val COL_TERMS_ROOT_KEY = "root_key"

    // Table: hadith_terms (composite PK: hid, term_id; WITHOUT ROWID)
    const val TABLE_HADITH_TERMS = "hadith_terms"
    const val COL_HT_HID = "hid"
    const val COL_HT_TERM_ID = "term_id"
    const val COL_HT_LEVEL = "level"

    val REQUIRED_SCHEMA: Map<String, List<String>> = linkedMapOf(
        TABLE_EXPLANATIONS to listOf(
            COL_EXP_ROOT_KEY,
            COL_EXP_BOOK,
            COL_EXP_NOTE,
            COL_EXP_TEXT
        ),
        TABLE_HADITH_INDEX to listOf(
            COL_HI_HID,
            COL_HI_UID
        ),
        TABLE_TERMS to listOf(
            COL_TERMS_TERM_ID,
            COL_TERMS_TERM,
            COL_TERMS_ROOT_KEY
        ),
        TABLE_HADITH_TERMS to listOf(
            COL_HT_HID,
            COL_HT_TERM_ID,
            COL_HT_LEVEL
        )
    )
}

data class RootExplanation(
    val rootKey: Int,
    val book: String,
    val note: String,
    val text: String,
    val isLinkedToHadith: Boolean = false
)

enum class RootsDbState {
    READY,
    MISSING,
    DOWNLOAD_FAILED,
    SCHEMA_INVALID,
    ERROR
}

data class WordExplanationResult(
    val clickedWord: String,
    val normalizedWord: String,
    val matchedTerms: List<String> = emptyList(),
    val matchedRootKeys: List<Int> = emptyList(),
    val hasHadithMatch: Boolean = false,
    val explanations: List<RootExplanation> = emptyList(),
    val dbState: RootsDbState = RootsDbState.READY
)

class RootsRepository private constructor(private val context: Context) {

    private val dbFile: File by lazy { File(context.filesDir, RootsSchema.DB_NAME) }
    private val tmpFile: File by lazy { File(context.filesDir, RootsSchema.TMP_DB_NAME) }
    private val dbMutex = Mutex()
    private var database: SQLiteDatabase? = null
    private var verifiedThisSession: Boolean = false
    private var schemaValidated: Boolean = false
    private var currentDbSource: String = ""

    private val _isDownloading = MutableStateFlow(false)
    val isDownloadingFlow: StateFlow<Boolean> = _isDownloading.asStateFlow()

    private val _schemaDiagnostics = MutableStateFlow("")
    val schemaDiagnosticsFlow: StateFlow<String> = _schemaDiagnostics.asStateFlow()

    private fun isValidSqliteFile(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() <= MIN_DB_SIZE_BYTES) {
            return false
        }
        return try {
            val header = ByteArray(SQLITE_HEADER_BYTES)
            var totalRead = 0
            FileInputStream(file).use { input ->
                while (totalRead < SQLITE_HEADER_BYTES) {
                    val read = input.read(header, totalRead, SQLITE_HEADER_BYTES - totalRead)
                    if (read <= 0) break
                    totalRead += read
                }
            }
            if (totalRead < SQLITE_HEADER_PREFIX.size) {
                false
            } else {
                SQLITE_HEADER_PREFIX.indices.all { i -> header[i] == SQLITE_HEADER_PREFIX[i] }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to validate SQLite header for ${file.name}", e)
            false
        }
    }

    /**
     * Resolves `roots.db` in the required order:
     * (a) `assets/roots.db` if present.
     * (b) `context.filesDir/roots.db` if previously downloaded and valid.
     * (c) Download from GitHub raw URL into `roots.db.tmp`, validate, then rename atomically.
     */
    private fun ensureDatabaseAvailable(): RootsDbState {
        val parent = context.filesDir
        if (!parent.exists() && !parent.mkdirs()) {
            Log.e(TAG, "Failed to create files directory: ${parent.absolutePath}")
            return RootsDbState.ERROR
        }

        // Fast path once already checked during this process lifetime.
        if (verifiedThisSession && isValidSqliteFile(dbFile)) {
            return RootsDbState.READY
        }

        // (a) Check app/src/main/assets/roots.db first.
        val assetResult = tryCopyFromAssets()
        if (assetResult == RootsDbState.READY) {
            currentDbSource = "assets"
            verifiedThisSession = true
            return RootsDbState.READY
        }

        // (b) Check previously downloaded or copied context.filesDir/roots.db.
        if (dbFile.exists()) {
            if (isValidSqliteFile(dbFile)) {
                if (currentDbSource.isEmpty()) currentDbSource = "filesDir"
                verifiedThisSession = true
                return RootsDbState.READY
            } else {
                Log.w(
                    TAG,
                    "Removing invalid ${RootsSchema.DB_NAME} from filesDir (size=${dbFile.length()} bytes)"
                )
                closeDatabase()
                dbFile.delete()
            }
        }

        // (c) Download from public GitHub raw URL.
        return downloadDatabaseViaTemp()
    }

    /**
     * Returns `RootsDbState.READY` when the asset exists and is validly copied/up-to-date,
     * or `null` when the asset is missing or unavailable so resolution falls through to (b) and (c).
     */
    private fun tryCopyFromAssets(): RootsDbState? {
        val assetLength: Long? = try {
            context.assets.openFd(RootsSchema.ASSET_NAME).use { it.length }
        } catch (_: FileNotFoundException) {
            return null
        } catch (_: Exception) {
            null
        }

        if (assetLength != null && assetLength > MIN_DB_SIZE_BYTES) {
            if (dbFile.exists() && dbFile.length() == assetLength && isValidSqliteFile(dbFile)) {
                return RootsDbState.READY
            }
            return copyAssetViaTemp(expectedSize = assetLength)
        }

        return copyAssetViaTemp(expectedSize = null)
    }

    private fun copyAssetViaTemp(expectedSize: Long?): RootsDbState? {
        return try {
            if (tmpFile.exists()) tmpFile.delete()

            val bytesCopied = context.assets.open(RootsSchema.ASSET_NAME).use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val copied = input.copyTo(output, bufferSize = COPY_BUFFER_SIZE)
                    output.flush()
                    try {
                        output.fd.sync()
                    } catch (_: Exception) {
                    }
                    copied
                }
            }

            if (bytesCopied <= MIN_DB_SIZE_BYTES ||
                (expectedSize != null && bytesCopied != expectedSize) ||
                !isValidSqliteFile(tmpFile)
            ) {
                Log.e(
                    TAG,
                    "Invalid asset copy of ${RootsSchema.ASSET_NAME}: copied=$bytesCopied, expected=$expectedSize"
                )
                return null
            }

            if (dbFile.exists() && dbFile.length() == bytesCopied && isValidSqliteFile(dbFile)) {
                return RootsDbState.READY
            }

            closeDatabase()

            val replaced = replaceFileAtomically(tmpFile, dbFile)
            if (!replaced || !dbFile.exists() || !isValidSqliteFile(dbFile)) {
                Log.e(TAG, "Failed to move temp file ${tmpFile.name} to ${dbFile.absolutePath}")
                return null
            }

            schemaValidated = false
            RootsDbState.READY
        } catch (_: FileNotFoundException) {
            Log.i(TAG, "Asset ${RootsSchema.ASSET_NAME} not found; checking filesDir/download.")
            null
        } catch (e: Exception) {
            Log.w(TAG, "Could not copy ${RootsSchema.ASSET_NAME} from assets", e)
            null
        } finally {
            if (tmpFile.exists()) {
                tmpFile.delete()
            }
        }
    }

    private fun downloadDatabaseViaTemp(): RootsDbState {
        var connection: HttpURLConnection? = null
        _isDownloading.value = true
        return try {
            if (tmpFile.exists()) tmpFile.delete()

            Log.i(TAG, "Downloading ${RootsSchema.DB_NAME} from $DOWNLOAD_URL")
            connection = (URL(DOWNLOAD_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                useCaches = false
            }

            val statusCode = connection.responseCode
            if (statusCode != HttpURLConnection.HTTP_OK) {
                Log.e(TAG, "Download failed with HTTP status $statusCode")
                verifiedThisSession = false
                return RootsDbState.DOWNLOAD_FAILED
            }

            val bytesDownloaded = connection.inputStream.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val copied = input.copyTo(output, bufferSize = COPY_BUFFER_SIZE)
                    output.flush()
                    try {
                        output.fd.sync()
                    } catch (_: Exception) {
                    }
                    copied
                }
            }

            if (bytesDownloaded <= MIN_DB_SIZE_BYTES || !isValidSqliteFile(tmpFile)) {
                Log.e(
                    TAG,
                    "Downloaded ${RootsSchema.DB_NAME} failed validation (size=$bytesDownloaded bytes)"
                )
                verifiedThisSession = false
                return RootsDbState.DOWNLOAD_FAILED
            }

            closeDatabase()

            val replaced = replaceFileAtomically(tmpFile, dbFile)
            if (!replaced || !isValidSqliteFile(dbFile)) {
                Log.e(TAG, "Failed to rename ${tmpFile.name} to ${dbFile.absolutePath}")
                verifiedThisSession = false
                return RootsDbState.DOWNLOAD_FAILED
            }

            currentDbSource = "downloaded"
            schemaValidated = false
            verifiedThisSession = true
            Log.i(TAG, "Downloaded ${RootsSchema.DB_NAME} successfully ($bytesDownloaded bytes)")
            RootsDbState.READY
        } catch (e: Exception) {
            Log.e(TAG, "Failed to download ${RootsSchema.DB_NAME}", e)
            verifiedThisSession = false
            RootsDbState.DOWNLOAD_FAILED
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Exception) {
            }
            if (tmpFile.exists()) {
                tmpFile.delete()
            }
            _isDownloading.value = false
        }
    }

    private fun replaceFileAtomically(source: File, target: File): Boolean {
        if (source.renameTo(target)) return true
        if (target.exists() && !target.delete()) return false
        return source.renameTo(target)
    }

    private fun closeDatabase() {
        try {
            database?.takeIf { it.isOpen }?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Error closing ${RootsSchema.DB_NAME}", e)
        } finally {
            database = null
            schemaValidated = false
        }
    }

    /**
     * Temporary diagnostic inspection: prints all actual table and column names from
     * `sqlite_master` and `PRAGMA table_info` to Logcat (tag: `RootsRepository`) and
     * updates [schemaDiagnosticsFlow] so the user can inspect/copy it on-device.
     */
    private fun inspectAndValidateSchema(db: SQLiteDatabase): String? {
        val actualTables = LinkedHashMap<String, List<String>>()
        db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                if (!cursor.isNull(0)) {
                    val tableName = cursor.getString(0)
                    if (!tableName.isNullOrEmpty()) {
                        actualTables[tableName] = emptyList()
                    }
                }
            }
        }

        for (tableName in actualTables.keys.toList()) {
            val safeName = tableName.replace("\"", "\"\"")
            val columns = mutableListOf<String>()
            db.rawQuery("PRAGMA table_info(\"$safeName\")", null).use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                if (nameIdx >= 0) {
                    while (cursor.moveToNext()) {
                        if (!cursor.isNull(nameIdx)) {
                            columns.add(cursor.getString(nameIdx))
                        }
                    }
                }
            }
            actualTables[tableName] = columns
        }

        val sizeBytes = dbFile.length()
        val sizeMb = String.format(Locale.US, "%.2f", sizeBytes / 1_048_576.0)
        Log.i(
            TAG,
            "=== ACTUAL SCHEMA (source=$currentDbSource, size=$sizeBytes B / $sizeMb MB) ==="
        )
        if (actualTables.isEmpty()) {
            Log.i(TAG, "No user tables found in ${RootsSchema.DB_NAME}")
        } else {
            for ((tableName, cols) in actualTables) {
                Log.i(TAG, "TABLE $tableName -> [${cols.joinToString(", ")}]")
            }
        }

        val missingDetails = mutableListOf<String>()
        for ((tableName, requiredColumns) in RootsSchema.REQUIRED_SCHEMA) {
            val existingColumns = actualTables[tableName]
            if (existingColumns == null) {
                missingDetails.add("missing table '$tableName'")
                continue
            }
            val missingColumns = requiredColumns.filter { it !in existingColumns }
            if (missingColumns.isNotEmpty()) {
                missingDetails.add(
                    "missing columns in '$tableName': ${missingColumns.joinToString(", ")}"
                )
            }
        }

        val diagnosticReport = buildString {
            appendLine("source: ${currentDbSource.ifEmpty { "unknown" }} | size: $sizeMb MB ($sizeBytes B)")
            if (actualTables.isEmpty()) {
                appendLine("tables: (none)")
            } else {
                appendLine("tables (${actualTables.size}):")
                for ((tableName, cols) in actualTables) {
                    appendLine("- $tableName(${cols.joinToString(", ")})")
                }
            }
            if (missingDetails.isEmpty()) {
                append("check: OK")
            } else {
                append("check: ${missingDetails.joinToString(" | ")}")
            }
        }
        _schemaDiagnostics.value = diagnosticReport

        return if (missingDetails.isEmpty()) null else missingDetails.joinToString(" | ")
    }

    private fun getReadOnlyDatabase(): Pair<SQLiteDatabase?, RootsDbState> {
        val availableState = ensureDatabaseAvailable()
        if (availableState != RootsDbState.READY) {
            return null to availableState
        }

        val existing = database
        if (existing != null && existing.isOpen && schemaValidated) {
            return existing to RootsDbState.READY
        }

        closeDatabase()

        val opened = try {
            SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open ${RootsSchema.DB_NAME} read-only", e)
            return null to RootsDbState.ERROR
        }

        val schemaError = try {
            inspectAndValidateSchema(opened)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to inspect/validate schema of ${RootsSchema.DB_NAME}", e)
            try {
                opened.close()
            } catch (_: Exception) {
            }
            return null to RootsDbState.ERROR
        }

        if (schemaError != null) {
            Log.e(TAG, "Schema mismatch in ${RootsSchema.DB_NAME}: $schemaError")
            try {
                opened.close()
            } catch (_: Exception) {
            }
            return null to RootsDbState.SCHEMA_INVALID
        }

        database = opened
        schemaValidated = true
        return opened to RootsDbState.READY
    }

    suspend fun close() {
        withContext(Dispatchers.IO) {
            dbMutex.withLock {
                closeDatabase()
            }
        }
    }

    /**
     * Full lookup pipeline executed strictly off the main thread (`Dispatchers.IO`) with a non-blocking `Mutex`:
     * 1. Normalize word (remove tashkeel, tatweel, punctuation, symbols; unify alif/hamza/ya/alif-maqsura/ta-marbuta).
     * 2. Try exact normalized word first, then strip prefixes & suffixes.
     * 3. Query `terms` with parameterized SQL and keep only the longest matching term length.
     * 4. Rank candidate `root_key`s by association with `hadithUid` via `hadith_index` & `hadith_terms`.
     * 5. Fetch explanations from `explanations` by `root_key`.
     */
    suspend fun lookupExplanationsForWord(
        rawWord: String,
        hadithUid: String?
    ): WordExplanationResult = withContext(Dispatchers.IO) {
        val normalized = normalizeArabicWord(rawWord)
        if (normalized.isEmpty()) {
            return@withContext WordExplanationResult(
                clickedWord = rawWord,
                normalizedWord = normalized
            )
        }

        val candidates = buildWordCandidates(normalized)
        if (candidates.isEmpty()) {
            return@withContext WordExplanationResult(
                clickedWord = rawWord,
                normalizedWord = normalized
            )
        }

        dbMutex.withLock {
            val (db, state) = getReadOnlyDatabase()
            if (db == null) {
                return@withContext WordExplanationResult(
                    clickedWord = rawWord,
                    normalizedWord = normalized,
                    dbState = state
                )
            }

            try {
                // Step 3: Search terms and keep only longest match(es)
                val termPlaceholders = List(candidates.size) { "?" }.joinToString(",")
                val termMatches = ArrayList<Pair<String, Int>>()
                val termsSql =
                    "SELECT DISTINCT ${RootsSchema.COL_TERMS_TERM}, ${RootsSchema.COL_TERMS_ROOT_KEY} " +
                        "FROM ${RootsSchema.TABLE_TERMS} " +
                        "WHERE ${RootsSchema.COL_TERMS_TERM} IN ($termPlaceholders)"

                db.rawQuery(termsSql, candidates.toTypedArray()).use { cursor ->
                    val idxTerm = cursor.getColumnIndex(RootsSchema.COL_TERMS_TERM)
                    val idxRoot = cursor.getColumnIndex(RootsSchema.COL_TERMS_ROOT_KEY)
                    while (cursor.moveToNext()) {
                        if (idxTerm < 0 || idxRoot < 0 || cursor.isNull(idxTerm) || cursor.isNull(idxRoot)) {
                            continue
                        }
                        val term = cursor.getString(idxTerm).orEmpty()
                        val rootKey = cursor.getInt(idxRoot)
                        if (term.isNotEmpty()) {
                            termMatches.add(term to rootKey)
                        }
                    }
                }

                if (termMatches.isEmpty()) {
                    return@withContext WordExplanationResult(
                        clickedWord = rawWord,
                        normalizedWord = normalized,
                        dbState = RootsDbState.READY
                    )
                }

                val maxLen = termMatches.maxOf { it.first.length }
                val longestMatches = termMatches.filter { it.first.length == maxLen }
                val matchedTerms = longestMatches.map { it.first }.distinct()
                val rootKeys = longestMatches.map { it.second }.distinct()

                // Step 4: Rank candidate root_keys by association with this hadith via hadith_index & hadith_terms
                val linkedLevels = HashMap<Int, Int>()
                if (!hadithUid.isNullOrBlank() && rootKeys.isNotEmpty()) {
                    val rootPlaceholders = List(rootKeys.size) { "?" }.joinToString(",")
                    val rankArgs = Array(rootKeys.size + 1) { index ->
                        if (index == 0) hadithUid else rootKeys[index - 1].toString()
                    }
                    val rankSql =
                        "SELECT t.${RootsSchema.COL_TERMS_ROOT_KEY}, MIN(ht.${RootsSchema.COL_HT_LEVEL}) AS best_level " +
                            "FROM ${RootsSchema.TABLE_HADITH_INDEX} hi " +
                            "INNER JOIN ${RootsSchema.TABLE_HADITH_TERMS} ht ON ht.${RootsSchema.COL_HT_HID} = hi.${RootsSchema.COL_HI_HID} " +
                            "INNER JOIN ${RootsSchema.TABLE_TERMS} t ON t.${RootsSchema.COL_TERMS_TERM_ID} = ht.${RootsSchema.COL_HT_TERM_ID} " +
                            "WHERE hi.${RootsSchema.COL_HI_UID} = ? AND t.${RootsSchema.COL_TERMS_ROOT_KEY} IN ($rootPlaceholders) " +
                            "GROUP BY t.${RootsSchema.COL_TERMS_ROOT_KEY}"

                    db.rawQuery(rankSql, rankArgs).use { cursor ->
                        val idxRoot = cursor.getColumnIndex(RootsSchema.COL_TERMS_ROOT_KEY)
                        val idxLevel = cursor.getColumnIndex("best_level")
                        while (cursor.moveToNext()) {
                            if (idxRoot < 0 || cursor.isNull(idxRoot)) continue
                            val rk = cursor.getInt(idxRoot)
                            val lvl = if (idxLevel >= 0 && !cursor.isNull(idxLevel)) {
                                cursor.getInt(idxLevel)
                            } else {
                                Int.MAX_VALUE
                            }
                            linkedLevels[rk] = lvl
                        }
                    }
                }

                val orderedRootKeys = rootKeys.withIndex()
                    .sortedWith(
                        compareBy<IndexedValue<Int>>(
                            { if (linkedLevels.containsKey(it.value)) 0 else 1 },
                            { linkedLevels[it.value] ?: Int.MAX_VALUE },
                            { it.index }
                        )
                    )
                    .map { it.value }

                // Step 5: Fetch explanations from explanations table by root_key
                val explanationsByRoot = LinkedHashMap<Int, MutableList<RootExplanation>>()
                for (rk in orderedRootKeys) {
                    explanationsByRoot[rk] = mutableListOf()
                }
                val expPlaceholders = List(orderedRootKeys.size) { "?" }.joinToString(",")
                val expSql =
                    "SELECT ${RootsSchema.COL_EXP_ROOT_KEY}, ${RootsSchema.COL_EXP_BOOK}, " +
                        "${RootsSchema.COL_EXP_NOTE}, ${RootsSchema.COL_EXP_TEXT} " +
                        "FROM ${RootsSchema.TABLE_EXPLANATIONS} " +
                        "WHERE ${RootsSchema.COL_EXP_ROOT_KEY} IN ($expPlaceholders)"

                db.rawQuery(expSql, orderedRootKeys.map { it.toString() }.toTypedArray()).use { cursor ->
                    val idxRoot = cursor.getColumnIndex(RootsSchema.COL_EXP_ROOT_KEY)
                    val idxBook = cursor.getColumnIndex(RootsSchema.COL_EXP_BOOK)
                    val idxNote = cursor.getColumnIndex(RootsSchema.COL_EXP_NOTE)
                    val idxText = cursor.getColumnIndex(RootsSchema.COL_EXP_TEXT)
                    while (cursor.moveToNext()) {
                        if (idxRoot < 0 || cursor.isNull(idxRoot)) continue
                        val rk = cursor.getInt(idxRoot)
                        val book = if (idxBook >= 0 && !cursor.isNull(idxBook)) cursor.getString(idxBook).orEmpty() else ""
                        val note = if (idxNote >= 0 && !cursor.isNull(idxNote)) cursor.getString(idxNote).orEmpty() else ""
                        val text = if (idxText >= 0 && !cursor.isNull(idxText)) cursor.getString(idxText).orEmpty() else ""
                        explanationsByRoot.getOrPut(rk) { mutableListOf() }.add(
                            RootExplanation(
                                rootKey = rk,
                                book = book,
                                note = note,
                                text = text,
                                isLinkedToHadith = linkedLevels.containsKey(rk)
                            )
                        )
                    }
                }

                val orderedExplanations = orderedRootKeys.flatMap { explanationsByRoot[it].orEmpty() }

                WordExplanationResult(
                    clickedWord = rawWord,
                    normalizedWord = normalized,
                    matchedTerms = matchedTerms,
                    matchedRootKeys = orderedRootKeys,
                    hasHadithMatch = linkedLevels.isNotEmpty(),
                    explanations = orderedExplanations,
                    dbState = RootsDbState.READY
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error querying explanations for word='$normalized' uid='$hadithUid'", e)
                WordExplanationResult(
                    clickedWord = rawWord,
                    normalizedWord = normalized,
                    dbState = RootsDbState.ERROR
                )
            }
        }
    }

    companion object {
        private const val TAG = "RootsRepository"
        private const val DOWNLOAD_URL =
            "https://raw.githubusercontent.com/nasseralahmed31/Hadith/main/app/src/main/assets/roots.db"
        private const val MIN_DB_SIZE_BYTES = 1_048_576L
        private const val SQLITE_HEADER_BYTES = 16
        private val SQLITE_HEADER_PREFIX = "SQLite format 3".toByteArray(Charsets.US_ASCII)
        private const val CONNECT_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 60_000
        private const val COPY_BUFFER_SIZE = 64 * 1024
        private const val MAX_CANDIDATES = 64

        private val STRIP_PREFIXES = listOf(
            "وال", "فال", "بال", "كال", "لل", "ال", "و", "ف", "ب", "ل", "ك"
        )

        private val STRIP_SUFFIXES = listOf(
            "هما", "كما", "كن", "كم", "هن", "هم", "ها", "نا", "ني", "وا", "ون", "ين", "ان", "ات", "يه", "ه", "ك", "ي"
        )

        @Volatile
        private var instance: RootsRepository? = null

        fun getInstance(context: Context): RootsRepository {
            return instance ?: synchronized(this) {
                instance ?: RootsRepository(context.applicationContext).also { instance = it }
            }
        }

        /**
         * Normalizes an Arabic word for `terms` lookup:
         * - Removes tashkeel, tatweel, punctuation, symbols, and invisible marks
         * - Unifies alif (أ/إ/آ/ٱ -> ا), ya & alif maqsura (ى/ئ -> ي), waw-hamza (ؤ -> و), and ta marbuta (ة -> ه)
         * - Keeps only standard Arabic letters (U+0621..U+064A)
         */
        fun normalizeArabicWord(raw: String): String {
            if (raw.isEmpty()) return ""
            val sb = StringBuilder(raw.length)
            for (c in raw) {
                when {
                    c == '\u0640' ||
                        c in '\u0610'..'\u061A' ||
                        c in '\u064B'..'\u065F' ||
                        c == '\u0670' ||
                        c in '\u06D6'..'\u06ED' -> continue
                    c == 'أ' || c == 'إ' || c == 'آ' || c == 'ٱ' -> sb.append('ا')
                    c == 'ى' || c == 'ئ' || c == '\u06CC' || c == '\u06D2' -> sb.append('ي')
                    c == 'ؤ' -> sb.append('و')
                    c == 'ة' || c == '\u06BE' || c == '\u06C1' || c == '\u06C3' -> sb.append('ه')
                    c == '\u06A9' -> sb.append('ك')
                    c in '\u0621'..'\u064A' -> sb.append(c)
                    else -> continue
                }
            }
            return sb.toString()
        }

        /**
         * Generates lookup candidates from [normalized]:
         * 1. Exact normalized word first.
         * 2. Prefix-stripped forms.
         * 3. Suffix-stripped forms.
         * 4. Prefix+suffix-stripped combinations (when remaining length >= 2).
         */
        fun buildWordCandidates(normalized: String): List<String> {
            if (normalized.isEmpty()) return emptyList()
            val candidates = LinkedHashSet<String>()
            candidates.add(normalized)

            val prefixStripped = ArrayList<String>()
            for (prefix in STRIP_PREFIXES) {
                if (normalized.startsWith(prefix)) {
                    val stripped = normalized.removePrefix(prefix)
                    if (stripped.length >= 2) {
                        candidates.add(stripped)
                        prefixStripped.add(stripped)
                    }
                }
            }

            for (suffix in STRIP_SUFFIXES) {
                if (normalized.endsWith(suffix)) {
                    val stripped = normalized.removeSuffix(suffix)
                    if (stripped.length >= 2) {
                        candidates.add(stripped)
                    }
                }
            }

            for (stem in prefixStripped) {
                for (suffix in STRIP_SUFFIXES) {
                    if (stem.endsWith(suffix)) {
                        val stripped = stem.removeSuffix(suffix)
                        if (stripped.length >= 2) {
                            candidates.add(stripped)
                        }
                    }
                }
            }

            return candidates.take(MAX_CANDIDATES)
        }
    }
}
