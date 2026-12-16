package com.example.mishkat.data.repository

import android.content.Context
import com.example.mishkat.data.local.*
import com.example.mishkat.data.model.*
import com.example.mishkat.data.remote.HadithClient
import com.example.mishkat.data.remote.HadeethEncRemoteApi
import com.google.gson.Gson
import kotlinx.coroutines.flow.StateFlow

class HadithRepository(context: Context) {
    private val hadithApi = HadithClient.api
    private val encApi = HadeethEncRemoteApi.create()
    private val gson = Gson()
    private val localStorage = LocalStorage(context)
    private val extendedStorage = ExtendedStorage(context)

    private val baseUrl = "https://nasseralahmed31.github.io/Hadith/data/"

    suspend fun getManifest(): ManifestResponse {
        return hadithApi.getManifest("${baseUrl}manifest.json")
    }

    suspend fun getCollectionDetail(collectionId: String): CollectionDetail {
        val url = "${baseUrl}collections/$collectionId/index.json"
        return hadithApi.getCollectionDetail(url)
    }

    suspend fun getPageHadiths(pagePath: String): List<Hadith> {
        val url = "$baseUrl$pagePath"
        return hadithApi.getHadiths(url)
    }

    suspend fun getExplanation(hadeethEncId: String): ExplanationResponse {
        return encApi.getExplanation(id = hadeethEncId)
    }

    val savedHadiths: StateFlow<List<SavedHadithRecord>> = localStorage.savedFlow
    val downloads: StateFlow<List<DownloadRecord>> = localStorage.downloadFlow
    val progressFlow: StateFlow<List<ReadingProgressRecord>> = extendedStorage.progressFlow
    val bookmarkFlow: StateFlow<List<BookmarkRecord>> = extendedStorage.bookmarkFlow
    val notesFlow: StateFlow<List<NoteRecord>> = extendedStorage.notesFlow
    val scheduleFlow: StateFlow<List<NotificationScheduleRecord>> = extendedStorage.scheduleFlow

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

    fun saveDownload(key: String, name: String, collectionName: String, pages: List<String>) {
        localStorage.saveDownload(key, name, collectionName, pages)
    }

    fun removeDownload(key: String) {
        localStorage.removeDownload(key)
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

    fun saveSchedule(schedule: NotificationScheduleRecord) {
        extendedStorage.saveSchedule(schedule)
    }

    fun removeSchedule(id: String) {
        extendedStorage.removeSchedule(id)
    }
}
