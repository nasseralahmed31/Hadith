package com.example.mishkat.data.local

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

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

data class ReadingPlanStats(
    val streakDays: Int = 0,
    val lastActiveDate: String = "",
    val todayDate: String = "",
    val todayReadUids: List<String> = emptyList(),
    val totalReadCount: Int = 0,
    val collectionReadUids: Map<String, List<String>> = emptyMap()
) {
    fun effectiveTodayCount(currentDate: String): Int =
        if (todayDate == currentDate) todayReadUids.size else 0
}

data class AppPreferences(
    val themeMode: String = "system",
    val notificationsEnabled: Boolean = true,
    val notificationHour: Int = 8,
    val notificationMinute: Int = 0,
    val readingFontSize: Float = 18f,
    val readingFontFamily: String = "cairo",
    val readingLineSpacing: Float = 1.75f,
    val showIsnad: Boolean = true,
    val dailyGoalTarget: Int = 5,
    val comfortableReadingMode: Boolean = false,
    val highlightMatnEnabled: Boolean = true,
    val showTashkeel: Boolean = true,
    val reduceMotion: Boolean = false,
    val lastVisitedTopicId: String? = null,
    val lastRandomHadithUid: String? = null,
    val favoriteTopicIds: List<String> = emptyList(),
    val recentSearches: List<String> = emptyList()
)

class ExtendedStorage(context: Context) {
    private val gson = Gson()
    private val progressFile = File(context.filesDir, "reading_progress.json")
    private val bookmarkFile = File(context.filesDir, "bookmarks.json")
    private val notesFile = File(context.filesDir, "hadith_notes.json")
    private val scheduleFile = File(context.filesDir, "notification_schedules.json")
    private val historyFile = File(context.filesDir, "reading_history.json")
    private val prefsFile = File(context.filesDir, "app_preferences_v2.json")
    private val legacyPrefsFile = File(context.filesDir, "app_preferences.json")
    private val readingPlanFile = File(context.filesDir, "reading_plan_stats.json")

    private val _progressFlow = MutableStateFlow<List<ReadingProgressRecord>>(loadList(progressFile))
    val progressFlow: StateFlow<List<ReadingProgressRecord>> = _progressFlow.asStateFlow()

    private val _bookmarkFlow = MutableStateFlow<List<BookmarkRecord>>(loadList(bookmarkFile))
    val bookmarkFlow: StateFlow<List<BookmarkRecord>> = _bookmarkFlow.asStateFlow()

    private val _notesFlow = MutableStateFlow<List<NoteRecord>>(loadList(notesFile))
    val notesFlow: StateFlow<List<NoteRecord>> = _notesFlow.asStateFlow()

    private val _scheduleFlow = MutableStateFlow<List<NotificationScheduleRecord>>(loadList(scheduleFile))
    val scheduleFlow: StateFlow<List<NotificationScheduleRecord>> = _scheduleFlow.asStateFlow()

    private val _historyFlow = MutableStateFlow<List<SavedHadithRecord>>(loadList(historyFile))
    val historyFlow: StateFlow<List<SavedHadithRecord>> = _historyFlow.asStateFlow()

    private val _prefsFlow = MutableStateFlow(loadPreferences())
    val prefsFlow: StateFlow<AppPreferences> = _prefsFlow.asStateFlow()

    private val _readingPlanFlow = MutableStateFlow(loadReadingPlanStats())
    val readingPlanFlow: StateFlow<ReadingPlanStats> = _readingPlanFlow.asStateFlow()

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
        } catch (_: Exception) {}
    }

    private fun loadPreferences(): AppPreferences {
        try {
            if (prefsFile.exists()) {
                val parsed = gson.fromJson(prefsFile.readText(), AppPreferences::class.java)
                if (parsed != null) return parsed
            }
            if (legacyPrefsFile.exists()) {
                val map = gson.fromJson<Map<String, Any>>(
                    legacyPrefsFile.readText(),
                    object : TypeToken<Map<String, Any>>() {}.type
                )
                return AppPreferences(
                    themeMode = (map["themeMode"] as? String) ?: "system",
                    notificationsEnabled = (map["notificationsEnabled"] as? Boolean) ?: true
                )
            }
        } catch (_: Exception) {}
        return AppPreferences()
    }

    private fun updatePrefs(transform: (AppPreferences) -> AppPreferences) {
        val updated = transform(_prefsFlow.value)
        _prefsFlow.value = updated
        try {
            prefsFile.writeText(gson.toJson(updated))
        } catch (_: Exception) {}
    }

    fun saveProgress(progress: ReadingProgressRecord) {
        val list = _progressFlow.value.toMutableList()
        list.removeAll { it.collectionId == progress.collectionId }
        list.add(0, progress)
        saveList(progressFile, list.take(20), _progressFlow)
    }

    fun addReadingHistory(record: SavedHadithRecord) {
        val list = _historyFlow.value.toMutableList()
        list.removeAll { it.id == record.id }
        list.add(0, record)
        saveList(historyFile, list.take(40), _historyFlow)
    }

    fun clearReadingHistory() {
        saveList(historyFile, emptyList(), _historyFlow)
    }

    fun addBookmark(bookmark: BookmarkRecord) {
        val list = _bookmarkFlow.value.toMutableList()
        list.removeAll { it.id == bookmark.id }
        list.add(0, bookmark)
        saveList(bookmarkFile, list, _bookmarkFlow)
    }

    fun removeBookmark(id: String) {
        val list = _bookmarkFlow.value.toMutableList()
        list.removeAll { it.id == id }
        saveList(bookmarkFile, list, _bookmarkFlow)
    }

    fun saveNote(hadithId: String, note: String) {
        val list = _notesFlow.value.toMutableList()
        list.removeAll { it.hadithId == hadithId }
        if (note.isNotBlank()) {
            list.add(0, NoteRecord(hadithId, note.trim(), System.currentTimeMillis()))
        }
        saveList(notesFile, list, _notesFlow)
    }

    fun getNote(hadithId: String): String? {
        return _notesFlow.value.find { it.hadithId == hadithId }?.note
    }

    fun saveSchedule(schedule: NotificationScheduleRecord) {
        val list = _scheduleFlow.value.toMutableList()
        list.removeAll { it.id == schedule.id }
        list.add(schedule)
        saveList(scheduleFile, list, _scheduleFlow)
    }

    fun removeSchedule(id: String) {
        val list = _scheduleFlow.value.toMutableList()
        list.removeAll { it.id == id }
        saveList(scheduleFile, list, _scheduleFlow)
    }

    fun getThemeMode(): String = _prefsFlow.value.themeMode
    fun setThemeMode(mode: String) = updatePrefs { it.copy(themeMode = mode) }

    fun getNotificationsEnabled(): Boolean = _prefsFlow.value.notificationsEnabled
    fun setNotificationsEnabled(enabled: Boolean) = updatePrefs { it.copy(notificationsEnabled = enabled) }

    fun setNotificationTime(hour: Int, minute: Int) = updatePrefs {
        it.copy(notificationHour = hour.coerceIn(0, 23), notificationMinute = minute.coerceIn(0, 59))
    }

    fun setReadingFontSize(sizeSp: Float) = updatePrefs {
        it.copy(readingFontSize = sizeSp.coerceIn(14f, 26f))
    }

    fun setComfortableReadingMode(enabled: Boolean) = updatePrefs {
        it.copy(comfortableReadingMode = enabled)
    }

    fun setHighlightMatnEnabled(enabled: Boolean) = updatePrefs {
        it.copy(highlightMatnEnabled = enabled)
    }

    fun setShowTashkeel(enabled: Boolean) = updatePrefs {
        it.copy(showTashkeel = enabled)
    }

    fun setReduceMotion(enabled: Boolean) = updatePrefs {
        it.copy(reduceMotion = enabled)
    }

    fun setLastVisitedTopicId(topicId: String?) = updatePrefs {
        it.copy(lastVisitedTopicId = topicId)
    }

    fun setLastRandomHadithUid(uid: String?) = updatePrefs {
        it.copy(lastRandomHadithUid = uid)
    }

    fun toggleFavoriteTopic(topicId: String) = updatePrefs { prefs ->
        val next = prefs.favoriteTopicIds.toMutableList()
        if (topicId in next) next.remove(topicId) else next.add(0, topicId)
        prefs.copy(favoriteTopicIds = next)
    }

    fun addRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        updatePrefs { prefs ->
            val next = prefs.recentSearches.filterNot { it == trimmed }.toMutableList()
            next.add(0, trimmed)
            prefs.copy(recentSearches = next.take(12))
        }
    }

    fun clearRecentSearches() = updatePrefs { it.copy(recentSearches = emptyList()) }

    fun setReadingFontFamily(fontKey: String) = updatePrefs {
        val safeKey = if (fontKey in setOf("cairo", "almarai", "amiri", "naskh")) fontKey else "cairo"
        it.copy(readingFontFamily = safeKey)
    }

    fun setReadingLineSpacing(multiplier: Float) = updatePrefs {
        it.copy(readingLineSpacing = multiplier.coerceIn(1.45f, 2.25f))
    }

    fun setShowIsnad(show: Boolean) = updatePrefs { it.copy(showIsnad = show) }

    fun setDailyGoalTarget(target: Int) = updatePrefs {
        it.copy(dailyGoalTarget = target.coerceIn(1, 50))
    }

    fun todayDateKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun yesterdayDateKey(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    private fun loadReadingPlanStats(): ReadingPlanStats {
        return try {
            if (readingPlanFile.exists()) {
                gson.fromJson(readingPlanFile.readText(), ReadingPlanStats::class.java) ?: ReadingPlanStats()
            } else {
                ReadingPlanStats()
            }
        } catch (_: Exception) {
            ReadingPlanStats()
        }
    }

    private fun saveReadingPlanStats(stats: ReadingPlanStats) {
        _readingPlanFlow.value = stats
        try {
            readingPlanFile.writeText(gson.toJson(stats))
        } catch (_: Exception) {}
    }

    fun recordHadithRead(uid: String, collectionId: String?) {
        if (uid.isBlank()) return
        val current = _readingPlanFlow.value
        val today = todayDateKey()
        val yesterday = yesterdayDateKey()

        val todayList = if (current.todayDate == today) current.todayReadUids.toMutableList() else mutableListOf()
        val isNewToday = uid !in todayList
        if (isNewToday) {
            todayList.add(uid)
        }

        val nextStreak = when {
            current.lastActiveDate == today -> current.streakDays.coerceAtLeast(1)
            current.lastActiveDate == yesterday -> current.streakDays + 1
            else -> 1
        }

        val nextCollections = current.collectionReadUids.toMutableMap()
        var isNewOverall = false
        if (!collectionId.isNullOrBlank()) {
            val colSet = nextCollections[collectionId]?.toMutableList() ?: mutableListOf()
            if (uid !in colSet) {
                colSet.add(uid)
                nextCollections[collectionId] = colSet
                isNewOverall = true
            }
        } else if (isNewToday) {
            isNewOverall = true
        }

        val updated = current.copy(
            streakDays = nextStreak,
            lastActiveDate = today,
            todayDate = today,
            todayReadUids = todayList,
            totalReadCount = current.totalReadCount + if (isNewOverall) 1 else 0,
            collectionReadUids = nextCollections
        )
        saveReadingPlanStats(updated)
    }

    fun getEffectiveStreak(): Int {
        val stats = _readingPlanFlow.value
        val today = todayDateKey()
        val yesterday = yesterdayDateKey()
        return if (stats.lastActiveDate == today || stats.lastActiveDate == yesterday) stats.streakDays else 0
    }
}
