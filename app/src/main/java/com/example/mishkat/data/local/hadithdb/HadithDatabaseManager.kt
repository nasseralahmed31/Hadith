package com.example.mishkat.data.local.hadithdb

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.example.mishkat.data.model.BookItem
import com.example.mishkat.data.model.CatalogItem
import com.example.mishkat.data.model.CollectionDetail
import com.example.mishkat.data.model.CollectionItem
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.model.ManifestResponse
import com.example.mishkat.data.search.ArabicNormalizer
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.GZIPInputStream

sealed class HadithDbState {
    data object Idle : HadithDbState()
    data class Initializing(val progressPercent: Int = 0) : HadithDbState()
    data object Ready : HadithDbState()
    data class Error(val message: String) : HadithDbState()
}

/**
 * Manages the read-only SQLite + FTS4 hadith database (`mishkat_hadiths.db`),
 * extracted atomically on first launch from `assets/data/mishkat_hadiths.db.gz_dat`.
 *
 * Strictly separate from `mishkat_user_data.db`.
 */
class HadithDatabaseManager private constructor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val initMutex = Mutex()
    private val dbLock = Any()

    @Volatile
    private var database: SQLiteDatabase? = null

    @Volatile
    private var cachedCollectionNames: Map<String, String>? = null

    @Volatile
    private var cachedTotalHadiths: Int? = null

    private val _state = MutableStateFlow<HadithDbState>(HadithDbState.Idle)
    val state: StateFlow<HadithDbState> = _state.asStateFlow()

    val isReady: Boolean
        get() = database?.isOpen == true

    suspend fun ensureDatabaseReady(): SQLiteDatabase = withContext(Dispatchers.IO) {
        database?.takeIf { it.isOpen }?.let { return@withContext it }
        initMutex.withLock {
            database?.takeIf { it.isOpen }?.let { return@withContext it }
            openReadOnlyBlocking()
        }
    }

    /**
     * Thread-safe blocking opener/extractor. Must be called off the main thread.
     */
    fun openReadOnlyBlocking(): SQLiteDatabase {
        database?.takeIf { it.isOpen }?.let { return it }
        synchronized(dbLock) {
            database?.takeIf { it.isOpen }?.let { return it }

            val dbFile = appContext.getDatabasePath(DB_NAME)
            val savedVersion = prefs.getInt(KEY_DB_VERSION, -1)
            val needsExtract = !dbFile.isFile || dbFile.length() == 0L || savedVersion != DB_VERSION

            if (needsExtract) {
                extractAtomically(dbFile)
            }

            val opened = try {
                SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                )
            } catch (firstErr: Exception) {
                Log.w(TAG, "Existing DB failed to open; re-extracting cleanly", firstErr)
                extractAtomically(dbFile)
                SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                )
            }

            database = opened
            _state.value = HadithDbState.Ready
            return opened
        }
    }

    private fun extractAtomically(dbFile: File) {
        _state.value = HadithDbState.Initializing(0)
        val parent = dbFile.parentFile ?: appContext.filesDir
        if (!parent.exists()) {
            parent.mkdirs()
        }
        val tmpFile = File(parent, "$DB_NAME.tmp")
        try {
            if (tmpFile.exists()) tmpFile.delete()

            val expectedRawBytes = ESTIMATED_RAW_BYTES
            var writtenBytes = 0L
            var lastReportedPct = -1

            appContext.assets.open(ASSET_PATH).use { rawAsset ->
                BufferedInputStream(rawAsset, BUFFER_SIZE).use { buffered ->
                    GZIPInputStream(buffered, BUFFER_SIZE).use { gzip ->
                        FileOutputStream(tmpFile).use { fos ->
                            val buf = ByteArray(BUFFER_SIZE)
                            while (true) {
                                val read = gzip.read(buf)
                                if (read <= 0) break
                                fos.write(buf, 0, read)
                                writtenBytes += read
                                val pct = ((writtenBytes * 100L) / expectedRawBytes)
                                    .toInt()
                                    .coerceIn(0, 99)
                                if (pct != lastReportedPct && pct % 5 == 0) {
                                    lastReportedPct = pct
                                    _state.value = HadithDbState.Initializing(pct)
                                }
                            }
                            fos.flush()
                            fos.fd.sync()
                        }
                    }
                }
            }

            // Close any lingering handle & clear stale journal/WAL sidecars before replacing
            database?.runCatching { close() }
            database = null
            deleteSidecars(dbFile)
            if (dbFile.exists()) {
                dbFile.delete()
            }

            if (!tmpFile.renameTo(dbFile)) {
                tmpFile.copyTo(dbFile, overwrite = true)
                tmpFile.delete()
            }

            prefs.edit().putInt(KEY_DB_VERSION, DB_VERSION).apply()
            cachedCollectionNames = null
            cachedTotalHadiths = null
            _state.value = HadithDbState.Initializing(100)
        } catch (e: Exception) {
            if (tmpFile.exists()) tmpFile.delete()
            _state.value = HadithDbState.Error(e.message ?: "تعذّر تجهيز قاعدة البيانات")
            throw e
        }
    }

    private fun deleteSidecars(dbFile: File) {
        val base = dbFile.absolutePath
        listOf("-wal", "-shm", "-journal").forEach { suffix ->
            val f = File("$base$suffix")
            if (f.exists()) f.delete()
        }
    }

    fun getTotalHadithsCountSync(): Int {
        cachedTotalHadiths?.let { return it }
        val db = openReadOnlyBlocking()
        val count = db.rawQuery("SELECT COUNT(*) FROM hadiths", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        cachedTotalHadiths = count
        return count
    }

    fun getCollectionNamesSync(): Map<String, String> {
        cachedCollectionNames?.let { return it }
        val db = openReadOnlyBlocking()
        val map = LinkedHashMap<String, String>(24)
        db.rawQuery("SELECT cid, title FROM collections ORDER BY col_order", null).use { c ->
            while (c.moveToNext()) {
                map[c.getString(0)] = c.getString(1)
            }
        }
        cachedCollectionNames = map
        return map
    }

    fun getManifestSync(): ManifestResponse {
        val db = openReadOnlyBlocking()
        val cols = ArrayList<CollectionItem>(24)
        var total = 0
        db.rawQuery(
            "SELECT cid, title, name_en, total_books, total_hadiths FROM collections ORDER BY col_order",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val cid = c.getString(0)
                val title = c.getString(1)
                val nameEn = c.getString(2).ifBlank { null }
                val totalBooks = c.getInt(3)
                val totalHadiths = c.getInt(4)
                total += totalHadiths
                cols.add(
                    CollectionItem(
                        id = cid,
                        nameAr = title,
                        name = nameEn,
                        hadithCount = totalHadiths,
                        bookCount = totalBooks
                    )
                )
            }
        }
        return ManifestResponse(totalHadiths = total, collections = cols)
    }

    fun getCollectionDetailSync(collectionId: String): CollectionDetail? {
        val db = openReadOnlyBlocking()
        val colMeta = db.rawQuery(
            "SELECT cid, title, total_hadiths FROM collections WHERE cid = ? LIMIT 1",
            arrayOf(collectionId)
        ).use { c ->
            if (!c.moveToFirst()) return null
            Triple(c.getString(0), c.getString(1), c.getInt(2))
        }

        val listType = object : TypeToken<List<String>>() {}.type
        val books = ArrayList<BookItem>(64)
        db.rawQuery(
            "SELECT bkey, title, name_en, total_hadiths, pages_json FROM books WHERE cid = ? ORDER BY book_order",
            arrayOf(collectionId)
        ).use { c ->
            while (c.moveToNext()) {
                val bkey = c.getString(0)
                val title = c.getString(1)
                val nameEn = c.getString(2).ifBlank { null }
                val hadithCount = c.getInt(3)
                val pagesJson = c.getString(4)
                val shortCodes: List<String> = runCatching {
                    gson.fromJson<List<String>>(pagesJson, listType)
                }.getOrNull().orEmpty()
                val fullPages = shortCodes.map { code -> reconstructPagePath(collectionId, bkey, code) }
                books.add(
                    BookItem(
                        key = bkey,
                        nameAr = title,
                        name = nameEn,
                        hadithCount = hadithCount,
                        pages = fullPages
                    )
                )
            }
        }
        return CollectionDetail(
            id = colMeta.first,
            nameAr = colMeta.second,
            hadithCount = colMeta.third,
            books = books
        )
    }

    fun getPageHadithsSync(pagePath: String): List<Hadith> {
        val parsed = parsePagePath(pagePath) ?: return emptyList()
        val (cid, bkey, pageCode) = parsed
        val db = openReadOnlyBlocking()
        val list = ArrayList<Hadith>(64)
        val sql = """
            SELECT h.id, h.ext_id, h.cid, h.bkey, h.book_num, COALESCE(b.title, ''),
                   h.hadith_num, h.narrator, h.isnad, h.matn, h.close,
                   h.in_book_ref, h.grade, h.enc, h.tids
            FROM hadiths h
            LEFT JOIN books b ON b.cid = h.cid AND b.bkey = h.bkey
            WHERE h.cid = ? AND h.bkey = ? AND h.page = ?
            ORDER BY h.page_idx
        """.trimIndent()
        db.rawQuery(sql, arrayOf(cid, bkey, pageCode)).use { c ->
            while (c.moveToNext()) {
                list.add(cursorToHadith(c))
            }
        }
        return list
    }

    fun getHadithByUidSync(uidOrId: String): Pair<Hadith, String>? {
        if (uidOrId.isBlank()) return null
        val db = openReadOnlyBlocking()
        val sql = """
            SELECT h.id, h.ext_id, h.cid, h.bkey, h.book_num, COALESCE(b.title, ''),
                   h.hadith_num, h.narrator, h.isnad, h.matn, h.close,
                   h.in_book_ref, h.grade, h.enc, h.tids, COALESCE(c.title, h.cid)
            FROM hadiths h
            LEFT JOIN books b ON b.cid = h.cid AND b.bkey = h.bkey
            LEFT JOIN collections c ON c.cid = h.cid
            WHERE h.id = ? OR h.ext_id = ?
            LIMIT 1
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(uidOrId, uidOrId)).use { c ->
            if (c.moveToFirst()) {
                val hadith = cursorToHadith(c)
                val cname = c.getString(15)
                Pair(hadith, cname)
            } else {
                null
            }
        }
    }

    fun getHadithByRowIdSync(rowId: Long): Pair<Hadith, String>? {
        val db = openReadOnlyBlocking()
        val sql = """
            SELECT h.id, h.ext_id, h.cid, h.bkey, h.book_num, COALESCE(b.title, ''),
                   h.hadith_num, h.narrator, h.isnad, h.matn, h.close,
                   h.in_book_ref, h.grade, h.enc, h.tids, COALESCE(c.title, h.cid)
            FROM hadiths h
            LEFT JOIN books b ON b.cid = h.cid AND b.bkey = h.bkey
            LEFT JOIN collections c ON c.cid = h.cid
            WHERE h.row_id = ?
            LIMIT 1
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(rowId.toString())).use { c ->
            if (c.moveToFirst()) {
                Pair(cursorToHadith(c), c.getString(15))
            } else {
                null
            }
        }
    }

    fun getCatalogItemByRowCursor(c: Cursor, computeNorm: Boolean = true): CatalogItem {
        val uid = c.getString(0)
        val extId = c.getString(1)
        val cid = c.getString(2)
        val cname = c.getString(3)
        val bkey = c.getString(4)
        val bname = c.getString(5)
        val page = c.getString(6)
        val idx = c.getInt(7)
        val num = c.getString(8)
        val nar = c.getString(9)
        val isnad = c.getString(10)
        val matn = c.getString(11)
        val close = c.getString(12)
        val grd = c.getString(13)
        val enc = c.getString(14)
        val tidsRaw = c.getString(15)
        val fullTxt = reconstructFullText(isnad, matn, close)
        val tids = if (tidsRaw.isNullOrBlank()) emptyList() else tidsRaw.split(',').filter { it.isNotEmpty() }
        val norm = if (computeNorm) ArabicNormalizer.normalize(fullTxt) else ""
        return CatalogItem(
            uid = uid,
            id = extId,
            cid = cid,
            cname = cname,
            bkey = bkey,
            bname = bname,
            ref = extId,
            num = num,
            nar = nar,
            txt = fullTxt,
            isnad = isnad,
            matn = matn,
            close = close,
            norm = norm,
            grd = grd,
            enc = enc,
            page = reconstructPagePath(cid, bkey, page),
            idx = idx,
            tids = tids
        )
    }

    fun close() {
        synchronized(dbLock) {
            database?.runCatching { close() }
            database = null
            cachedCollectionNames = null
            cachedTotalHadiths = null
            _state.value = HadithDbState.Idle
        }
    }

    companion object {
        private const val TAG = "HadithDatabaseManager"
        const val DB_NAME = "mishkat_hadiths.db"
        const val ASSET_PATH = "data/mishkat_hadiths.db.gz_dat"
        const val DB_VERSION = 1
        private const val PREFS_NAME = "mishkat_hadith_db_meta"
        private const val KEY_DB_VERSION = "extracted_schema_version"
        private const val BUFFER_SIZE = 65_536
        private const val ESTIMATED_RAW_BYTES = 75_948_032L

        const val CATALOG_SELECT_COLUMNS = """
            h.id, h.ext_id, h.cid, COALESCE(c.title, h.cid), h.bkey, COALESCE(b.title, ''),
            h.page, h.page_idx, h.hadith_num, h.narrator, h.isnad, h.matn, h.close,
            h.grade, h.enc, h.tids
        """

        @Volatile
        private var instance: HadithDatabaseManager? = null

        fun getInstance(context: Context): HadithDatabaseManager {
            return instance ?: synchronized(this) {
                instance ?: HadithDatabaseManager(context.applicationContext).also {
                    instance = it
                }
            }
        }

        internal fun resetForTests() {
            synchronized(this) {
                instance?.close()
                instance = null
            }
        }

        /**
         * Reconstructs the exact full Arabic hadith text from `isnad`, `matn`, and `close`
         * without storing a redundant `txt` column in SQLite.
         *
         * Handles legacy mid-word boundary splits in source data (e.g. `قَالَ` + `تْ` -> `قَالَتْ`).
         */
        fun reconstructFullText(isnad: String, matn: String, close: String): String {
            val cleanIsnad = isnad.trim()
            val cleanMatn = matn.trim()
            val cleanClose = close.trim()
            val sb = StringBuilder(cleanIsnad.length + cleanMatn.length + cleanClose.length + 4)

            if (cleanIsnad.isNotEmpty()) {
                sb.append(cleanIsnad)
            }
            if (cleanMatn.isNotEmpty()) {
                if (sb.isNotEmpty()) {
                    val joinWithoutSpace = cleanMatn.startsWith("تْ") ||
                        cleanMatn.startsWith("تِ") ||
                        cleanMatn.startsWith("ونَ") ||
                        cleanMatn.startsWith(":")
                    if (!joinWithoutSpace) sb.append(' ')
                }
                sb.append(cleanMatn)
            }
            if (cleanClose.isNotEmpty()) {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(cleanClose)
            }
            return sb.toString()
        }

        fun reconstructPagePath(cid: String, bkey: String, pageCode: String): String {
            val cleanCode = pageCode.removeSuffix(".json")
            return if (cleanCode.startsWith("collections/")) {
                if (cleanCode.endsWith(".json")) cleanCode else "$cleanCode.json"
            } else {
                "collections/$cid/pages/$bkey/$cleanCode.json"
            }
        }

        fun parsePagePath(pagePath: String): Triple<String, String, String>? {
            val normalized = pagePath.trim().removePrefix("data/").removePrefix("/")
            val parts = normalized.split('/')
            // Expected: collections / <cid> / pages / <bkey> / <page>.json
            if (parts.size >= 5 && parts[0] == "collections" && parts[2] == "pages") {
                val cid = parts[1]
                val bkey = parts[3]
                val code = parts[4].removeSuffix(".json")
                if (cid.isNotBlank() && bkey.isNotBlank() && code.isNotBlank()) {
                    return Triple(cid, bkey, code)
                }
            }
            return null
        }

        fun cursorToHadith(c: Cursor): Hadith {
            val uid = c.getString(0)
            val extId = c.getString(1)
            val cid = c.getString(2)
            val bkey = c.getString(3)
            val bookNum = c.getString(4)
            val bname = c.getString(5)
            val num = c.getString(6)
            val nar = c.getString(7)
            val isnad = c.getString(8)
            val matn = c.getString(9)
            val close = c.getString(10)
            val inBookRef = c.getString(11)
            val grd = c.getString(12)
            val enc = c.getString(13)
            val tidsRaw = c.getString(14)
            val fullTxt = reconstructFullText(isnad, matn, close)
            val tids = if (tidsRaw.isNullOrBlank()) null else tidsRaw.split(',').filter { it.isNotEmpty() }
            return Hadith(
                uid = uid,
                id = extId.ifBlank { uid },
                hadithId = extId.ifBlank { uid },
                collectionId = cid,
                bookNumber = bookNum.ifBlank { bkey },
                bookNameAr = bname.ifBlank { null },
                reference = extId.ifBlank { null },
                inBookReference = inBookRef.ifBlank { bname.ifBlank { extId.ifBlank { null } } },
                hadithNumber = num.ifBlank { null },
                narrator = nar.ifBlank { null },
                textAr = fullTxt,
                isnadAr = isnad.ifBlank { null },
                matnAr = matn.ifBlank { null },
                closingAr = close.ifBlank { null },
                gradeAr = grd.ifBlank { null },
                hadeethencId1 = enc.ifBlank { null },
                explanationId = enc.ifBlank { null },
                hadeethencId2 = enc.ifBlank { null },
                topicIds = tids
            )
        }

        /**
         * Sanitizes tokens for SQLite FTS4 MATCH syntax so punctuation or reserved operators
         * can never cause a syntax exception at runtime.
         */
        fun sanitizeFtsToken(raw: String): String {
            val sb = StringBuilder(raw.length)
            for (ch in raw) {
                if ((ch in '\u0621'..'\u064A') || ch.isLetterOrDigit()) {
                    sb.append(ch)
                }
            }
            return sb.toString()
        }

        fun buildFts4MatchQuery(
            tokens: List<String>,
            useOr: Boolean = false,
            prefixMatch: Boolean = false
        ): String {
            val cleaned = tokens
                .map { sanitizeFtsToken(it) }
                .filter { it.length >= 2 }
                .distinct()
                .take(12)
            if (cleaned.isEmpty()) return ""
            val joiner = if (useOr) " OR " else " "
            return cleaned.joinToString(joiner) { tok ->
                if (prefixMatch && tok.length >= 3) "$tok*" else tok
            }
        }
    }
}
