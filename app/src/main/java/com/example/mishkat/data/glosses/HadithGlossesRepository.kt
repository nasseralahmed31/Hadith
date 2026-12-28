package com.example.mishkat.data.glosses

import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteStatement
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * نموذج كلمة غريبة واحدة وشرحها كما ترد في ملف glosses_all.jsonl
 */
data class GlossWord(
    val word: String,
    val gloss: String,
    val confidence: String = ""
)

/**
 * حالات تحميل وفهرسة ملف الشروح للعمل بلا إنترنت
 */
sealed class GlossesLoadState {
    data object Idle : GlossesLoadState()
    data class Downloading(
        val bytesRead: Long,
        val totalBytes: Long
    ) : GlossesLoadState() {
        val progress: Float?
            get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
    }
    data class Indexing(val linesProcessed: Int) : GlossesLoadState()
    data class Ready(val totalEntries: Int, val fromNetwork: Boolean) : GlossesLoadState()
    data class Error(val message: String) : GlossesLoadState()
}

/**
 * مستودع شروح غريب الحديث:
 * - يفحص أولاً الفهرس الموجود في الذاكرة (Map) ثم قاعدة SQLite المحلية الدائمة داخل filesDir
 *   (المكافئ الأصلي لـ IndexedDB في أندرويد، ولا يحذفه النظام تلقائياً مثل الكاش).
 * - إذا لم تتوفر البيانات محلياً ينزّل glosses_all.jsonl مرة واحدة فقط، ويحلّله سطراً بسطر،
 *   ويخزّنه محلياً ثم يبني فهرساً في الذاكرة مفتاحه معرّف الحديث (uid) للاستجابة الفورية.
 */
class HadithGlossesRepository private constructor(private val context: Context) {

    private val dbFile: File by lazy { File(context.filesDir, DB_NAME) }
    private val dbTmpFile: File by lazy { File(context.filesDir, DB_TMP_NAME) }
    private val rawTmpFile: File by lazy { File(context.filesDir, RAW_TMP_NAME) }

    private val mutex = Mutex()

    // فهرس سريع في الذاكرة: المفتاح هو معرّف الحديث (uid)
    @Volatile
    private var memoryIndex: Map<String, List<GlossWord>>? = null

    private val _stateFlow = MutableStateFlow<GlossesLoadState>(GlossesLoadState.Idle)
    val stateFlow: StateFlow<GlossesLoadState> = _stateFlow.asStateFlow()

    // إشعار يُعرض مرة واحدة بعد اكتمال التحميل والتخزين المحلي
    private val _offlineReadyBanner = MutableStateFlow(false)
    val offlineReadyBanner: StateFlow<Boolean> = _offlineReadyBanner.asStateFlow()

    // حالة الاتصال بالإنترنت الفعلية
    private val _isOnlineFlow = MutableStateFlow(checkCurrentlyOnline())
    val isOnlineFlow: StateFlow<Boolean> = _isOnlineFlow.asStateFlow()

    private var networkCallbackRegistered = false

    init {
        registerNetworkMonitor()
    }

    /**
     * يُخفي رسالة "الشرح جاهز للعمل بلا إنترنت" بعد قراءتها
     */
    fun dismissOfflineReadyBanner() {
        _offlineReadyBanner.value = false
    }

    /**
     * يضمن تحميل البيانات محلياً وبناء الفهرس في الذاكرة عند أول تشغيل أو عند الضغط على "إعادة المحاولة"
     */
    suspend fun ensureLoaded(forceRetry: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!forceRetry && memoryIndex != null && _stateFlow.value is GlossesLoadState.Ready) {
            return@withContext true
        }
        mutex.withLock {
            if (!forceRetry && memoryIndex != null && _stateFlow.value is GlossesLoadState.Ready) {
                return@withLock true
            }
            if (forceRetry && _stateFlow.value is GlossesLoadState.Error) {
                _stateFlow.value = GlossesLoadState.Idle
            }
            loadOrDownloadLocked()
        }
    }

    /**
     * جلب شروح حديث واحد بسرعة عبر معرّف الحديث (uid).
     * تعيد قائمة فارغة إذا لم يوجد شرح للحديث أو كانت قائمته فارغة.
     */
    suspend fun getGlossesForHadith(hadithUid: String?): List<GlossWord> =
        withContext(Dispatchers.IO) {
            val cleanUid = hadithUid?.trim().orEmpty()
            if (cleanUid.isEmpty()) return@withContext emptyList()

            // قراءة فورية من فهرس الذاكرة إن كان جاهزاً
            memoryIndex?.let { index ->
                return@withContext index[cleanUid].orEmpty()
            }

            mutex.withLock {
                memoryIndex?.let { index ->
                    return@withLock index[cleanUid].orEmpty()
                }
                val loaded = loadOrDownloadLocked()
                if (!loaded) return@withLock emptyList()
                memoryIndex?.get(cleanUid).orEmpty()
            }
        }

    /**
     * التحقق من وجود الفهرس في الذاكرة قبل طلب أي تحميل (للاستخدام الفوري في الواجهة)
     */
    fun getCachedGlossesOrNull(hadithUid: String?): List<GlossWord>? {
        val cleanUid = hadithUid?.trim().orEmpty()
        if (cleanUid.isEmpty()) return emptyList()
        return memoryIndex?.let { it[cleanUid].orEmpty() }
    }

    private fun loadOrDownloadLocked(): Boolean {
        val parent = context.filesDir
        if (!parent.exists() && !parent.mkdirs()) {
            _stateFlow.value = GlossesLoadState.Error("تعذّر تجهيز مساحة التخزين المحلية على الجهاز")
            return false
        }

        // 1. إذا وُجدت نسخة محلية في SQLite نقرأ منها دائماً قبل أي طلب شبكة
        val existingSource = readStoredSourceKey(dbFile)
        val assetSource = findAssetSource()
        if (assetSource != null && existingSource != assetSource.sourceKey) {
            val ok = try {
                _stateFlow.value = GlossesLoadState.Indexing(0)
                context.assets.open(assetSource.path).use { stream ->
                    importStreamToDatabaseLocked(
                        inputStream = stream,
                        isGzip = assetSource.path.endsWith(".gz", ignoreCase = true),
                        sourceKey = assetSource.sourceKey
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed importing asset '${assetSource.path}'", e)
                false
            }
            if (ok) {
                return loadMemoryIndexFromDbLocked(fromNetwork = false)
            }
        }

        // 2. قراءة من قاعدة SQLite المحلية إن كانت موجودة وسليمة (يعمل بلا إنترنت تماماً)
        if (existingSource != null) {
            val loadedFromDisk = loadMemoryIndexFromDbLocked(fromNetwork = false)
            if (loadedFromDisk) return true
        }

        // 3. فحص ملف محلي داخل مجلد التطبيق إن وُجد
        val localFile = LOCAL_FILE_CANDIDATES
            .map { File(context.filesDir, it) }
            .firstOrNull { it.exists() && it.isFile && it.length() > 0L }
        if (localFile != null) {
            val localKey = "file:${localFile.name}:${localFile.length()}:${localFile.lastModified()}"
            val ok = try {
                _stateFlow.value = GlossesLoadState.Indexing(0)
                FileInputStream(localFile).use { stream ->
                    importStreamToDatabaseLocked(
                        inputStream = stream,
                        isGzip = localFile.name.endsWith(".gz", ignoreCase = true),
                        sourceKey = localKey
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed importing local file '${localFile.name}'", e)
                false
            }
            if (ok) {
                return loadMemoryIndexFromDbLocked(fromNetwork = false)
            }
        }

        // 4. لا توجد بيانات محلية بعد: تحقّق من الاتصال وحمّل الملف مرة واحدة فقط
        if (!checkCurrentlyOnline()) {
            _stateFlow.value = GlossesLoadState.Error(
                "لا يوجد اتصال بالإنترنت لتحميل ملف الشرح لأول مرة. تحقق من الاتصال ثم اضغط إعادة المحاولة."
            )
            return false
        }

        val downloaded = downloadAndIndexLocked()
        if (!downloaded) {
            // إذا لم تتوفر بيانات محلية نظهر رسالة خطأ واضحة بالعربية
            if (_stateFlow.value !is GlossesLoadState.Error) {
                _stateFlow.value = GlossesLoadState.Error(
                    "تعذّر تحميل ملف الشرح. تحقق من الإنترنت ثم أعد المحاولة."
                )
            }
            return false
        }

        val ready = loadMemoryIndexFromDbLocked(fromNetwork = true)
        if (ready) {
            _offlineReadyBanner.value = true
        }
        return ready
    }

    /**
     * يقرأ قاعدة SQLite المحلية ويبني فهرس Map في الذاكرة للوصول الفوري بالـ uid
     */
    private fun loadMemoryIndexFromDbLocked(fromNetwork: Boolean): Boolean {
        if (!dbFile.exists() || !dbFile.isFile || dbFile.length() == 0L) return false
        return try {
            val map = HashMap<String, List<GlossWord>>(32_768)
            SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            ).use { db ->
                db.rawQuery(
                    "SELECT $COL_UID, $COL_WORDS_JSON FROM $TABLE_GLOSSES",
                    null
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        if (cursor.isNull(0) || cursor.isNull(1)) continue
                        val uid = cursor.getString(0)?.trim().orEmpty()
                        val json = cursor.getString(1).orEmpty()
                        if (uid.isEmpty() || json.isEmpty()) continue
                        val words = parseWordsJson(json)
                        if (words.isNotEmpty()) {
                            map[uid] = words
                        }
                    }
                }
            }
            memoryIndex = map
            _stateFlow.value = GlossesLoadState.Ready(
                totalEntries = map.size,
                fromNetwork = fromNetwork
            )
            Log.i(TAG, "Memory index ready: ${map.size} hadiths with glosses")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed loading memory index from SQLite", e)
            false
        }
    }

    private fun downloadAndIndexLocked(): Boolean {
        for ((idx, url) in DOWNLOAD_URLS.withIndex()) {
            var connection: HttpURLConnection? = null
            try {
                if (rawTmpFile.exists()) rawTmpFile.delete()
                _stateFlow.value = GlossesLoadState.Downloading(bytesRead = 0L, totalBytes = -1L)

                connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = true
                    useCaches = false
                }

                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_NOT_FOUND && idx < DOWNLOAD_URLS.lastIndex) {
                    // جرّب المسار البديل في المستودع إذا أعاد الرابط الأول 404
                    Log.w(TAG, "URL returned 404, trying fallback: $url")
                    continue
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    Log.e(TAG, "Download failed (HTTP $code) from $url")
                    _stateFlow.value = GlossesLoadState.Error(
                        "تعذّر تحميل ملف الشرح من المصدر (رمز الخطأ $code)."
                    )
                    return false
                }

                val totalBytes = connection.contentLengthLong
                var bytesRead = 0L
                var lastReportTime = 0L

                connection.inputStream.use { input ->
                    FileOutputStream(rawTmpFile).use { output ->
                        val buffer = ByteArray(IO_BUFFER_SIZE)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            bytesRead += read
                            val now = System.currentTimeMillis()
                            if (now - lastReportTime >= PROGRESS_THROTTLE_MS) {
                                _stateFlow.value = GlossesLoadState.Downloading(bytesRead, totalBytes)
                                lastReportTime = now
                            }
                        }
                        output.flush()
                        try {
                            output.fd.sync()
                        } catch (_: Exception) {
                        }
                    }
                }
                _stateFlow.value = GlossesLoadState.Downloading(bytesRead, totalBytes.coerceAtLeast(bytesRead))

                if (bytesRead <= MIN_VALID_JSONL_BYTES || !looksLikeJsonl(rawTmpFile)) {
                    _stateFlow.value = GlossesLoadState.Error(
                        "الملف الذي تم تحميله غير صالح. يرجى إعادة المحاولة."
                    )
                    return false
                }

                val remoteKey = "remote:$url:$bytesRead"
                _stateFlow.value = GlossesLoadState.Indexing(0)
                val indexed = FileInputStream(rawTmpFile).use { stream ->
                    importStreamToDatabaseLocked(
                        inputStream = stream,
                        isGzip = false,
                        sourceKey = remoteKey
                    )
                }
                if (!indexed) {
                    _stateFlow.value = GlossesLoadState.Error(
                        "حدث خطأ أثناء فهرسة ملف الشرح محلياً. يرجى إعادة المحاولة."
                    )
                }
                return indexed
            } catch (e: Exception) {
                Log.e(TAG, "Error downloading glosses from $url", e)
                if (idx == DOWNLOAD_URLS.lastIndex) {
                    _stateFlow.value = GlossesLoadState.Error(
                        "انقطع الاتصال أثناء تحميل ملف الشرح. تحقق من الإنترنت ثم أعد المحاولة."
                    )
                    return false
                }
            } finally {
                try {
                    connection?.disconnect()
                } catch (_: Exception) {
                }
                if (rawTmpFile.exists()) {
                    rawTmpFile.delete()
                }
            }
        }
        return false
    }

    /**
     * يحلّل ملف JSONL سطراً بسطر داخل معاملة SQLite واحدة، ويتجاهل الأحاديث الفارغة والأسطر التالفة
     */
    private fun importStreamToDatabaseLocked(
        inputStream: InputStream,
        isGzip: Boolean,
        sourceKey: String
    ): Boolean {
        if (dbTmpFile.exists()) dbTmpFile.delete()
        var tempDb: SQLiteDatabase? = null
        var insertStmt: SQLiteStatement? = null
        var linesProcessed = 0
        var insertedCount = 0

        return try {
            tempDb = SQLiteDatabase.openOrCreateDatabase(dbTmpFile, null)
            tempDb.execSQL(
                "CREATE TABLE IF NOT EXISTS $TABLE_GLOSSES (" +
                    "$COL_UID TEXT PRIMARY KEY, " +
                    "$COL_WORDS_JSON TEXT NOT NULL" +
                    ")"
            )
            tempDb.execSQL(
                "CREATE TABLE IF NOT EXISTS $TABLE_META (" +
                    "$COL_META_KEY TEXT PRIMARY KEY, " +
                    "$COL_META_VALUE TEXT NOT NULL" +
                    ")"
            )

            tempDb.beginTransaction()
            insertStmt = tempDb.compileStatement(
                "INSERT OR REPLACE INTO $TABLE_GLOSSES ($COL_UID, $COL_WORDS_JSON) VALUES (?, ?)"
            )

            val decoded = if (isGzip) {
                GZIPInputStream(BufferedInputStream(inputStream, IO_BUFFER_SIZE))
            } else {
                BufferedInputStream(inputStream, IO_BUFFER_SIZE)
            }

            BufferedReader(InputStreamReader(decoded, Charsets.UTF_8), IO_BUFFER_SIZE).use { reader ->
                while (true) {
                    val rawLine = reader.readLine() ?: break
                    val line = rawLine.trim()
                    if (line.isEmpty()) continue
                    linesProcessed++

                    if (linesProcessed % 2_500 == 0) {
                        _stateFlow.value = GlossesLoadState.Indexing(linesProcessed)
                    }

                    val parsed = parseJsonlLine(line) ?: continue
                    val (uid, sanitizedJson) = parsed
                    if (sanitizedJson == null) continue

                    insertStmt.clearBindings()
                    insertStmt.bindString(1, uid)
                    insertStmt.bindString(2, sanitizedJson)
                    insertStmt.executeInsert()
                    insertedCount++
                }
            }

            tempDb.compileStatement(
                "INSERT OR REPLACE INTO $TABLE_META ($COL_META_KEY, $COL_META_VALUE) VALUES (?, ?)"
            ).use { metaStmt ->
                metaStmt.bindString(1, META_SOURCE_KEY)
                metaStmt.bindString(2, sourceKey)
                metaStmt.executeInsert()

                metaStmt.clearBindings()
                metaStmt.bindString(1, META_COUNT_KEY)
                metaStmt.bindString(2, insertedCount.toString())
                metaStmt.executeInsert()
            }

            tempDb.setTransactionSuccessful()
            tempDb.endTransaction()
            insertStmt.close()
            insertStmt = null
            tempDb.close()
            tempDb = null

            if (insertedCount == 0) {
                Log.w(TAG, "Imported 0 valid gloss entries from sourceKey='$sourceKey'")
                return false
            }

            replaceFileAtomically(dbTmpFile, dbFile)
        } catch (e: Exception) {
            Log.e(TAG, "Failed importing glosses JSONL to SQLite", e)
            try {
                if (tempDb?.inTransaction() == true) tempDb.endTransaction()
            } catch (_: Exception) {
            }
            false
        } finally {
            try {
                insertStmt?.close()
            } catch (_: Exception) {
            }
            try {
                tempDb?.takeIf { it.isOpen }?.close()
            } catch (_: Exception) {
            }
            if (dbTmpFile.exists()) {
                dbTmpFile.delete()
            }
        }
    }

    private fun parseJsonlLine(line: String): Pair<String, String?>? {
        return try {
            val obj = JSONObject(line)
            val uid = obj.optString("uid", "").trim()
            if (uid.isEmpty()) return null

            val wordsArray = obj.optJSONArray("words") ?: return uid to null
            if (wordsArray.length() == 0) return uid to null

            val cleaned = JSONArray()
            for (i in 0 until wordsArray.length()) {
                val item = wordsArray.optJSONObject(i) ?: continue
                val word = item.optString("word", "").trim()
                val gloss = item.optString("gloss", "").trim()
                if (word.isEmpty() || gloss.isEmpty()) continue
                val confidence = if (item.isNull("confidence")) "" else item.optString("confidence", "").trim()
                cleaned.put(
                    JSONObject().apply {
                        put("word", word)
                        put("gloss", gloss)
                        if (confidence.isNotEmpty()) put("confidence", confidence)
                    }
                )
            }
            if (cleaned.length() == 0) uid to null else uid to cleaned.toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun parseWordsJson(json: String): List<GlossWord> {
        return try {
            val array = JSONArray(json)
            val list = ArrayList<GlossWord>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val word = obj.optString("word", "").trim()
                val gloss = obj.optString("gloss", "").trim()
                if (word.isEmpty() || gloss.isEmpty()) continue
                val confidence = if (obj.isNull("confidence")) "" else obj.optString("confidence", "").trim()
                list.add(GlossWord(word = word, gloss = gloss, confidence = confidence))
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun looksLikeJsonl(file: File): Boolean {
        return try {
            BufferedReader(InputStreamReader(FileInputStream(file), Charsets.UTF_8)).use { reader ->
                var line = reader.readLine()
                while (line != null && line.isBlank()) line = reader.readLine()
                line?.trimStart()?.startsWith('{') == true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun readStoredSourceKey(file: File): String? {
        if (!file.exists() || !file.isFile || file.length() == 0L) return null
        return try {
            SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery(
                    "SELECT $COL_META_VALUE FROM $TABLE_META WHERE $COL_META_KEY = ? LIMIT 1",
                    arrayOf(META_SOURCE_KEY)
                ).use { cursor ->
                    if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private data class AssetSource(val path: String, val sourceKey: String)

    private fun findAssetSource(): AssetSource? {
        val lastUpdate = getAppLastUpdateTime()
        for (path in ASSET_CANDIDATES) {
            try {
                context.assets.open(path).use { }
                val sizePart = try {
                    context.assets.openFd(path).use { it.length.toString() }
                } catch (_: Exception) {
                    "compressed"
                }
                return AssetSource(path = path, sourceKey = "asset:$path:$sizePart:$lastUpdate")
            } catch (_: FileNotFoundException) {
                continue
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun replaceFileAtomically(source: File, target: File): Boolean {
        if (source.renameTo(target)) return true
        if (target.exists() && !target.delete()) return false
        return source.renameTo(target)
    }

    private fun getAppLastUpdateTime(): Long {
        return try {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            pkgInfo.lastUpdateTime
        } catch (_: Exception) {
            0L
        }
    }

    private fun checkCurrentlyOnline(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    // مراقبة حالة الإنترنت مباشرة دون أخطاء عند الانقطاع
    private fun registerNetworkMonitor() {
        if (networkCallbackRegistered) return
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(
                request,
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        _isOnlineFlow.value = true
                    }

                    override fun onLost(network: Network) {
                        _isOnlineFlow.value = checkCurrentlyOnline()
                    }
                }
            )
            networkCallbackRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to register NetworkCallback", e)
        }
    }

    companion object {
        private const val TAG = "HadithGlossesRepository"
        private const val DB_NAME = "hadith_glosses.db"
        private const val DB_TMP_NAME = "hadith_glosses.db.tmp"
        private const val RAW_TMP_NAME = "glosses_all.jsonl.tmp"

        private const val TABLE_GLOSSES = "glosses"
        private const val COL_UID = "uid"
        private const val COL_WORDS_JSON = "words_json"

        private const val TABLE_META = "glosses_meta"
        private const val COL_META_KEY = "key"
        private const val COL_META_VALUE = "value"
        private const val META_SOURCE_KEY = "source_key"
        private const val META_COUNT_KEY = "row_count"

        // الرابط المطلوب أولاً ثم المسار الاحتياطي داخل data/
        private val DOWNLOAD_URLS = listOf(
            "https://raw.githubusercontent.com/nasseralahmed31/Hadith/main/glosses_all.jsonl",
            "https://raw.githubusercontent.com/nasseralahmed31/Hadith/main/data/glosses_all.jsonl"
        )

        private const val IO_BUFFER_SIZE = 64 * 1024
        private const val CONNECT_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 60_000
        private const val MIN_VALID_JSONL_BYTES = 100L
        private const val PROGRESS_THROTTLE_MS = 120L

        private val ASSET_CANDIDATES = listOf(
            "glosses_all.jsonl.gz",
            "glosses_all.jsonl",
            "data/glosses_all.jsonl.gz",
            "data/glosses_all.jsonl"
        )

        private val LOCAL_FILE_CANDIDATES = listOf(
            "glosses_all.jsonl.gz",
            "glosses_all.jsonl"
        )

        @Volatile
        private var instance: HadithGlossesRepository? = null

        fun getInstance(context: Context): HadithGlossesRepository {
            return instance ?: synchronized(this) {
                instance ?: HadithGlossesRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
