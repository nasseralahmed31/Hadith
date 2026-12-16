package com.example.mishkat.data.local

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class ReadingProgressRecord(
    val collectionId: String,
    val collectionName: String,
    val bookKey: String,
    val bookName: String,
    val pageIndex: Int,
    val updatedAt: Long
)

data class BookmarkRecord(
    val id: String,
    val collectionName: String,
    val bookName: String,
    val hadithJson: String,
    val label: String,
    val createdAt: Long
)

data class NoteRecord(
    val hadithId: String,
    val note: String,
    val updatedAt: Long
)

data class NotificationScheduleRecord(
    val id: String,
    val timeStr: String,
    val hour: Int,
    val minute: Int,
    val mode: String,
    val targetValue: String,
    val enabled: Boolean
)

class ExtendedStorage(context: Context) {
    private val gson = Gson()
    private val progressFile = File(context.filesDir, "reading_progress.json")
    private val bookmarkFile = File(context.filesDir, "bookmarks.json")
    private val notesFile = File(context.filesDir, "hadith_notes.json")
    private val scheduleFile = File(context.filesDir, "notification_schedules.json")

    private val _progressFlow = MutableStateFlow<List<ReadingProgressRecord>>(loadList(progressFile))
    val progressFlow: StateFlow<List<ReadingProgressRecord>> = _progressFlow.asStateFlow()

    private val _bookmarkFlow = MutableStateFlow<List<BookmarkRecord>>(loadList(bookmarkFile))
    val bookmarkFlow: StateFlow<List<BookmarkRecord>> = _bookmarkFlow.asStateFlow()

    private val _notesFlow = MutableStateFlow<List<NoteRecord>>(loadList(notesFile))
    val notesFlow: StateFlow<List<NoteRecord>> = _notesFlow.asStateFlow()

    private val _scheduleFlow = MutableStateFlow<List<NotificationScheduleRecord>>(loadList(scheduleFile))
    val scheduleFlow: StateFlow<List<NotificationScheduleRecord>> = _scheduleFlow.asStateFlow()

    private inline fun <reified T> loadList(file: File): List<T> {
        return try {
            if (file.exists()) {
                val json = file.readText()
                val type = object : TypeToken<List<T>>() {}.type
                gson.fromJson(json, type) ?: emptyList()
            } else emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private inline fun <reified T> saveList(file: File, list: List<T>, flow: MutableStateFlow<List<T>>) {
        try {
            file.writeText(gson.toJson(list))
            flow.value = list
        } catch (e: Exception) {}
    }

    fun saveProgress(progress: ReadingProgressRecord) {
        val list = loadList<ReadingProgressRecord>(progressFile).toMutableList()
        list.removeAll { it.collectionId == progress.collectionId }
        list.add(0, progress)
        saveList(progressFile, list, _progressFlow)
    }

    fun addBookmark(bookmark: BookmarkRecord) {
        val list = loadList<BookmarkRecord>(bookmarkFile).toMutableList()
        list.removeAll { it.id == bookmark.id }
        list.add(0, bookmark)
        saveList(bookmarkFile, list, _bookmarkFlow)
    }

    fun removeBookmark(id: String) {
        val list = loadList<BookmarkRecord>(bookmarkFile).toMutableList()
        list.removeAll { it.id == id }
        saveList(bookmarkFile, list, _bookmarkFlow)
    }

    fun saveNote(hadithId: String, note: String) {
        val list = loadList<NoteRecord>(notesFile).toMutableList()
        list.removeAll { hadithId == it.hadithId }
        list.add(0, NoteRecord(hadithId, note, System.currentTimeMillis()))
        saveList(notesFile, list, _notesFlow)
    }

    fun getNote(hadithId: String): String? {
        return loadList<NoteRecord>(notesFile).find { it.hadithId == hadithId }?.note
    }

    fun saveSchedule(schedule: NotificationScheduleRecord) {
        val list = loadList<NotificationScheduleRecord>(scheduleFile).toMutableList()
        list.removeAll { it.id == schedule.id }
        list.add(schedule)
        saveList(scheduleFile, list, _scheduleFlow)
    }

    fun removeSchedule(id: String) {
        val list = loadList<NotificationScheduleRecord>(scheduleFile).toMutableList()
        list.removeAll { it.id == id }
        saveList(scheduleFile, list, _scheduleFlow)
    }

    private val prefsFile = File(context.filesDir, "app_preferences.json")

    fun getThemeMode(): String {
        return try {
            if (prefsFile.exists()) {
                val json = prefsFile.readText()
                val map = gson.fromJson<Map<String, Any>>(json, object : TypeToken<Map<String, Any>>() {}.type)
                (map["themeMode"] as? String) ?: "system"
            } else "system"
        } catch (e: Exception) {
            "system"
        }
    }

    fun setThemeMode(mode: String) {
        try {
            val map = if (prefsFile.exists()) {
                gson.fromJson<MutableMap<String, Any>>(prefsFile.readText(), object : TypeToken<MutableMap<String, Any>>() {}.type) ?: mutableMapOf()
            } else mutableMapOf()
            map["themeMode"] = mode
            prefsFile.writeText(gson.toJson(map))
        } catch (e: Exception) {}
    }

    fun getNotificationsEnabled(): Boolean {
        return try {
            if (prefsFile.exists()) {
                val map = gson.fromJson<Map<String, Any>>(prefsFile.readText(), object : TypeToken<Map<String, Any>>() {}.type)
                (map["notificationsEnabled"] as? Boolean) ?: true
            } else true
        } catch (e: Exception) {
            true
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        try {
            val map = if (prefsFile.exists()) {
                gson.fromJson<MutableMap<String, Any>>(prefsFile.readText(), object : TypeToken<MutableMap<String, Any>>() {}.type) ?: mutableMapOf()
            } else mutableMapOf()
            map["notificationsEnabled"] = enabled
            prefsFile.writeText(gson.toJson(map))
        } catch (e: Exception) {}
    }
}
