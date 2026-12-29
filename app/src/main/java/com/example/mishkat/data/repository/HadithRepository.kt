package com.example.mishkat.data.repository

import android.content.Context
import com.example.mishkat.data.local.*
import com.example.mishkat.data.local.userdb.UserDataRepository
import com.example.mishkat.data.model.*
import com.example.mishkat.data.remote.HadithClient
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

class HadithRepository(
    private val context: Context,
    userDataRepo: UserDataRepository = UserDataRepository(context)
) {
    private val hadithApi = HadithClient.api
    private val gson = Gson()
    private val localStorage = LocalStorage(userDataRepo)
    private val extendedStorage = ExtendedStorage(userDataRepo)

    private val baseUrl = "https://nasseralahmed31.github.io/Hadith/data/"

    private var cachedManifest: ManifestResponse? = null
    private val cachedCollectionDetails = HashMap<String, CollectionDetail>()

    suspend fun getManifest(): ManifestResponse = withContext(Dispatchers.IO) {
        cachedManifest?.let { return@withContext it }
        val loaded = try {
            val assetStream = context.assets.open("data/manifest.json")
            val json = assetStream.bufferedReader().use { it.readText() }
            gson.fromJson(json, ManifestResponse::class.java)
        } catch (_: Exception) {
            hadithApi.getManifest("${baseUrl}manifest.json")
        }
        cachedManifest = loaded
        loaded
    }

    suspend fun getCollectionDetail(collectionId: String): CollectionDetail = withContext(Dispatchers.IO) {
        cachedCollectionDetails[collectionId]?.let { return@withContext it }
        val loaded = try {
            val assetPath = "data/collections/$collectionId/index.json"
            val assetStream = context.assets.open(assetPath)
            val json = assetStream.bufferedReader().use { it.readText() }
            gson.fromJson(json, CollectionDetail::class.java)
        } catch (_: Exception) {
            val url = "${baseUrl}collections/$collectionId/index.json"
            hadithApi.getCollectionDetail(url)
        }
        cachedCollectionDetails[collectionId] = loaded
        loaded
    }

    suspend fun getPageHadiths(pagePath: String): List<Hadith> = withContext(Dispatchers.IO) {
        try {
            val assetPath = "data/$pagePath"
            val assetStream = context.assets.open(assetPath)
            val json = assetStream.bufferedReader().use { it.readText() }
            val type = object : TypeToken<List<Hadith>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (_: Exception) {
            val url = "$baseUrl$pagePath"
            hadithApi.getHadiths(url)
        }
    }

    val savedHadiths: StateFlow<List<SavedHadithRecord>> = localStorage.savedFlow
    val progressFlow: StateFlow<List<ReadingProgressRecord>> = extendedStorage.progressFlow
    val bookmarkFlow: StateFlow<List<BookmarkRecord>> = extendedStorage.bookmarkFlow
    val notesFlow: StateFlow<List<NoteRecord>> = extendedStorage.notesFlow
    val hadithNotesFlow: StateFlow<List<HadithNoteEntry>> = extendedStorage.hadithNotesFlow
    val scheduleFlow: StateFlow<List<NotificationScheduleRecord>> = extendedStorage.scheduleFlow
    val historyFlow: StateFlow<List<SavedHadithRecord>> = extendedStorage.historyFlow

    fun saveHadith(hadith: Hadith, collectionName: String) {
        val json = gson.toJson(hadith)
        localStorage.saveHadith(hadith.uniqueId, collectionName, json)
    }

    fun removeSavedHadith(id: String) {
        localStorage.removeSaved(id)
    }

    fun isSaved(id: String): Boolean {
        return localStorage.isSaved(id)
    }

    fun recordHistory(hadith: Hadith, collectionName: String) {
        val json = gson.toJson(hadith)
        extendedStorage.addReadingHistory(
            SavedHadithRecord(
                id = hadith.uniqueId,
                collectionName = collectionName,
                hadithJson = json,
                savedAt = System.currentTimeMillis()
            )
        )
    }

    fun saveProgress(record: ReadingProgressRecord) {
        extendedStorage.saveProgress(record)
    }

    fun addBookmark(record: BookmarkRecord) {
        extendedStorage.addBookmark(record)
    }

    fun removeBookmark(id: String) {
        extendedStorage.removeBookmark(id)
    }

    fun saveNote(hadithId: String, note: String) {
        extendedStorage.saveNote(hadithId, note)
    }

    fun getNote(hadithId: String): String? {
        return extendedStorage.getNote(hadithId)
    }

    fun addHadithNote(hadithId: String, note: String): HadithNoteEntry? =
        extendedStorage.addHadithNote(hadithId, note)

    fun updateHadithNote(noteId: String, newText: String): Boolean =
        extendedStorage.updateHadithNote(noteId, newText)

    fun deleteHadithNote(noteId: String): Boolean =
        extendedStorage.deleteHadithNote(noteId)
}
