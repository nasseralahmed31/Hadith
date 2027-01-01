package com.example.mishkat.data.local

import android.content.Context
import com.example.mishkat.data.local.userdb.UserDataRepository
import com.example.mishkat.data.local.userdb.clearHistoryDb
import com.example.mishkat.data.local.userdb.clearSearchHistoryDb
import com.example.mishkat.data.local.userdb.recordSearchQuery
import com.example.mishkat.data.local.userdb.removeBookmarkDb
import com.example.mishkat.data.local.userdb.removeScheduleDb
import com.example.mishkat.data.local.userdb.saveAppPreferencesDb
import com.example.mishkat.data.local.userdb.saveBookmarkDb
import com.example.mishkat.data.local.userdb.saveHistoryDb
import com.example.mishkat.data.local.userdb.saveNoteDb
import com.example.mishkat.data.local.userdb.saveProgressDb
import com.example.mishkat.data.local.userdb.saveReadingPlanStatsDb
import com.example.mishkat.data.local.userdb.saveScheduleDb
import com.example.mishkat.data.local.userdb.addHadithNoteDb
import com.example.mishkat.data.local.userdb.deleteHadithNoteDb
import com.example.mishkat.data.local.userdb.updateHadithNoteDb
import kotlinx.coroutines.flow.StateFlow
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

data class HadithNoteEntry(
    val noteId: String,
    val hadithId: String,
    val note: String,
    val createdAt: Long,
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
    val recentSearches: List<String> = emptyList(),
    val hasSeenSpotlightTour: Boolean = false,
    val randomHadithGradeFilter: String = com.example.mishkat.data.grades.HadithGradeFilters.SAHIH
)

/**
 * Compatibility facade backed by the unified local SQLite [UserDataRepository].
 * Eliminates duplicate JSON writes while preserving 100% of existing APIs.
 */
class ExtendedStorage(
    private val userRepo: UserDataRepository
) {
    constructor(context: Context) : this(UserDataRepository(context))

    val progressFlow: StateFlow<List<ReadingProgressRecord>> = userRepo.progressFlow
    val bookmarkFlow: StateFlow<List<BookmarkRecord>> = userRepo.bookmarksFlow
    val notesFlow: StateFlow<List<NoteRecord>> = userRepo.notesFlow
    val hadithNotesFlow: StateFlow<List<HadithNoteEntry>> = userRepo.hadithNotesFlow
    val scheduleFlow: StateFlow<List<NotificationScheduleRecord>> = userRepo.scheduleFlow
    val historyFlow: StateFlow<List<SavedHadithRecord>> = userRepo.historyFlow
    val prefsFlow: StateFlow<AppPreferences> = userRepo.prefsFlow
    val readingPlanFlow: StateFlow<ReadingPlanStats> = userRepo.readingPlanFlow

    private fun updatePrefs(transform: (AppPreferences) -> AppPreferences) {
        val updated = transform(prefsFlow.value)
        userRepo.saveAppPreferencesDb(updated)
    }

    fun saveProgress(progress: ReadingProgressRecord) {
        userRepo.saveProgressDb(progress)
    }

    fun addReadingHistory(record: SavedHadithRecord) {
        userRepo.saveHistoryDb(record)
    }

    fun clearReadingHistory() {
        userRepo.clearHistoryDb()
    }

    fun addBookmark(bookmark: BookmarkRecord) {
        userRepo.saveBookmarkDb(bookmark)
    }

    fun removeBookmark(id: String) {
        userRepo.removeBookmarkDb(id)
    }

    fun saveNote(hadithId: String, note: String) {
        userRepo.saveNoteDb(hadithId, note)
    }

    fun getNote(hadithId: String): String? {
        return notesFlow.value.find { it.hadithId == hadithId }?.note
    }

    fun addHadithNote(hadithId: String, note: String): HadithNoteEntry? =
        userRepo.addHadithNoteDb(hadithId, note)

    fun updateHadithNote(noteId: String, newText: String): Boolean =
        userRepo.updateHadithNoteDb(noteId, newText)

    fun deleteHadithNote(noteId: String): Boolean =
        userRepo.deleteHadithNoteDb(noteId)

    fun getNotesForHadith(hadithId: String): List<HadithNoteEntry> =
        hadithNotesFlow.value.filter { it.hadithId == hadithId }

    fun saveSchedule(schedule: NotificationScheduleRecord) {
        userRepo.saveScheduleDb(schedule)
    }

    fun removeSchedule(id: String) {
        userRepo.removeScheduleDb(id)
    }

    fun getThemeMode(): String = prefsFlow.value.themeMode
    fun setThemeMode(mode: String) = updatePrefs { it.copy(themeMode = mode) }

    fun getNotificationsEnabled(): Boolean = prefsFlow.value.notificationsEnabled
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

    fun setHasSeenSpotlightTour(seen: Boolean) = updatePrefs {
        it.copy(hasSeenSpotlightTour = seen)
    }

    fun setRandomHadithGradeFilter(filterKey: String) = updatePrefs {
        it.copy(randomHadithGradeFilter = filterKey.ifBlank { com.example.mishkat.data.grades.HadithGradeFilters.SAHIH })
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
        userRepo.recordSearchQuery(trimmed)
        updatePrefs { prefs ->
            val next = prefs.recentSearches.filterNot { it == trimmed }.toMutableList()
            next.add(0, trimmed)
            prefs.copy(recentSearches = next.take(12))
        }
    }

    fun clearRecentSearches() {
        userRepo.clearSearchHistoryDb()
        updatePrefs { it.copy(recentSearches = emptyList()) }
    }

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

    fun recordHadithRead(uid: String, collectionId: String?) {
        if (uid.isBlank()) return
        val current = readingPlanFlow.value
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

        val nextCollections = LinkedHashMap<String, List<String>>()
        current.collectionReadUids.forEach { (k, v) ->
            if (k.isNotBlank()) nextCollections[k] = v.filter { it.isNotBlank() }.distinct()
        }
        val alreadyTrackedAnywhere = nextCollections.values.any { uid in it } || uid in current.todayReadUids
        if (!collectionId.isNullOrBlank()) {
            val colSet = LinkedHashSet(nextCollections[collectionId].orEmpty())
            colSet.add(uid)
            nextCollections[collectionId] = colSet.toList()
        }
        val uniqueAllCount = LinkedHashSet<String>().apply {
            addAll(todayList)
            nextCollections.values.forEach { addAll(it) }
        }.size

        val updated = current.copy(
            streakDays = nextStreak,
            lastActiveDate = today,
            todayDate = today,
            todayReadUids = todayList.distinct(),
            totalReadCount = maxOf(
                if (alreadyTrackedAnywhere) current.totalReadCount else current.totalReadCount + 1,
                uniqueAllCount
            ),
            collectionReadUids = nextCollections
        )
        userRepo.saveReadingPlanStatsDb(updated)
    }

    fun getEffectiveStreak(): Int {
        val stats = readingPlanFlow.value
        val today = todayDateKey()
        val yesterday = yesterdayDateKey()
        return if (stats.lastActiveDate == today || stats.lastActiveDate == yesterday) stats.streakDays else 0
    }
}
