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

class WirdStorage(context: Context) {
    private val gson = Gson()
    private val configFile = File(context.filesDir, "wird_config.json")
    private val sessionFile = File(context.filesDir, "wird_session.json")
    private val historyFile = File(context.filesDir, "wird_history.json")

    private val _configFlow = MutableStateFlow(loadConfig())
    val configFlow: StateFlow<WirdConfig> = _configFlow.asStateFlow()

    private val _sessionFlow = MutableStateFlow(loadSession())
    val sessionFlow: StateFlow<WirdDailySession> = _sessionFlow.asStateFlow()

    private val _historyFlow = MutableStateFlow(loadHistory())
    val historyFlow: StateFlow<List<WirdReadEntry>> = _historyFlow.asStateFlow()

    private fun dateFormat() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun todayDateKey(): String = dateFormat().format(Date())

    private fun dateKeyOffset(daysOffset: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, daysOffset)
        return dateFormat().format(cal.time)
    }

    private fun arabicShortDay(cal: Calendar): String = when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.SATURDAY -> "سبت"
        Calendar.SUNDAY -> "أحد"
        Calendar.MONDAY -> "إثن"
        Calendar.TUESDAY -> "ثلا"
        Calendar.WEDNESDAY -> "أرب"
        Calendar.THURSDAY -> "خمي"
        Calendar.FRIDAY -> "جمع"
        else -> ""
    }

    private fun loadConfig(): WirdConfig = try {
        if (configFile.exists()) {
            gson.fromJson(configFile.readText(), WirdConfig::class.java)?.let { cfg ->
                cfg.copy(
                    dailyTarget = cfg.dailyTarget.coerceIn(1, 200),
                    reminderHour = cfg.reminderHour.coerceIn(0, 23),
                    reminderMinute = cfg.reminderMinute.coerceIn(0, 59)
                )
            } ?: WirdConfig()
        } else {
            WirdConfig()
        }
    } catch (_: Exception) {
        WirdConfig()
    }

    private fun loadSession(): WirdDailySession = try {
        if (sessionFile.exists()) {
            gson.fromJson(sessionFile.readText(), WirdDailySession::class.java) ?: WirdDailySession()
        } else {
            WirdDailySession()
        }
    } catch (_: Exception) {
        WirdDailySession()
    }

    private fun loadHistory(): List<WirdReadEntry> = try {
        if (historyFile.exists()) {
            val type = object : TypeToken<List<WirdReadEntry>>() {}.type
            gson.fromJson<List<WirdReadEntry>>(historyFile.readText(), type) ?: emptyList()
        } else {
            emptyList()
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun persistConfig(cfg: WirdConfig) {
        val safe = cfg.copy(
            dailyTarget = cfg.dailyTarget.coerceIn(1, 200),
            reminderHour = cfg.reminderHour.coerceIn(0, 23),
            reminderMinute = cfg.reminderMinute.coerceIn(0, 59)
        )
        _configFlow.value = safe
        try {
            configFile.writeText(gson.toJson(safe))
        } catch (_: Exception) {}
    }

    private fun persistSession(session: WirdDailySession) {
        _sessionFlow.value = session
        try {
            sessionFile.writeText(gson.toJson(session))
        } catch (_: Exception) {}
    }

    private fun persistHistory(list: List<WirdReadEntry>) {
        val deduped = list.distinctBy { "${it.dateKey}|${it.hadithUid}" }
        _historyFlow.value = deduped
        try {
            historyFile.writeText(gson.toJson(deduped))
        } catch (_: Exception) {}
    }

    fun updateConfig(config: WirdConfig, todayKey: String = todayDateKey()) {
        persistConfig(config)
        val curSession = _sessionFlow.value
        if (curSession.dateKey == todayKey) {
            val safeTarget = config.dailyTarget.coerceIn(1, 200)
            persistSession(
                curSession.copy(
                    targetCount = safeTarget,
                    goalCompleted = curSession.completedUids.size >= safeTarget
                )
            )
        }
    }

    fun saveSessionQueue(
        dateKey: String,
        targetCount: Int,
        sourceSignature: String,
        queueUids: List<String>,
        preserveExistingProgress: Boolean = true
    ) {
        val cur = _sessionFlow.value
        val sameDay = preserveExistingProgress && cur.dateKey == dateKey
        val preservedCompleted = if (sameDay) cur.completedUids.distinct() else emptyList()
        val distinctQueue = queueUids.distinct()
        val mergedQueue = if (sameDay && preservedCompleted.isNotEmpty()) {
            (preservedCompleted + distinctQueue.filterNot { it in preservedCompleted })
                .take(maxOf(targetCount, preservedCompleted.size))
        } else {
            distinctQueue
        }
        val safeTarget = targetCount.coerceIn(1, 200)
        val restoredIdx = if (sameDay) cur.currentIndex.coerceIn(0, (mergedQueue.size - 1).coerceAtLeast(0)) else 0
        persistSession(
            WirdDailySession(
                dateKey = dateKey,
                targetCount = safeTarget,
                hadithUids = mergedQueue,
                completedUids = preservedCompleted,
                currentIndex = restoredIdx,
                goalCompleted = preservedCompleted.size >= safeTarget,
                sourceSignature = sourceSignature
            )
        )
    }

    fun appendQueueUids(additionalUids: List<String>, dateKey: String = todayDateKey()) {
        val cur = _sessionFlow.value
        if (cur.dateKey != dateKey || additionalUids.isEmpty()) return
        val existing = cur.hadithUids.toSet()
        val fresh = additionalUids.distinct().filterNot { it in existing }
        if (fresh.isEmpty()) return
        persistSession(cur.copy(hadithUids = cur.hadithUids + fresh))
    }

    fun saveCurrentIndex(index: Int, dateKey: String = todayDateKey()) {
        val cur = _sessionFlow.value
        if (cur.dateKey != dateKey || cur.hadithUids.isEmpty()) return
        val safeIdx = index.coerceIn(0, cur.hadithUids.lastIndex)
        if (safeIdx != cur.currentIndex) {
            persistSession(cur.copy(currentIndex = safeIdx))
        }
    }

    /**
     * Marks a hadith as read ONLY when explicitly confirmed by the user.
     * Strictly deduplicates within the same day so the same hadith is never counted twice.
     */
    fun markHadithCompleted(
        hadithUid: String,
        collectionId: String,
        collectionName: String,
        dateKey: String = todayDateKey(),
        timestamp: Long = System.currentTimeMillis()
    ): WirdMarkResult {
        val cfg = _configFlow.value
        val cur = _sessionFlow.value
        val target = cfg.dailyTarget.coerceIn(1, 200)

        val baseSession = if (cur.dateKey == dateKey) {
            cur
        } else {
            WirdDailySession(
                dateKey = dateKey,
                targetCount = target,
                hadithUids = listOf(hadithUid),
                completedUids = emptyList(),
                currentIndex = 0,
                goalCompleted = false,
                sourceSignature = cfg.sourceSignature
            )
        }

        val alreadyCompletedInSession = hadithUid in baseSession.completedUids
        val history = _historyFlow.value
        val alreadyInHistoryToday = history.any { it.dateKey == dateKey && it.hadithUid == hadithUid }

        if (alreadyCompletedInSession || alreadyInHistoryToday) {
            val syncedCompleted = if (!alreadyCompletedInSession) {
                baseSession.completedUids + hadithUid
            } else {
                baseSession.completedUids
            }
            val done = syncedCompleted.size >= target
            if (!alreadyCompletedInSession || baseSession.goalCompleted != done || baseSession.targetCount != target) {
                persistSession(
                    baseSession.copy(
                        completedUids = syncedCompleted,
                        targetCount = target,
                        goalCompleted = done
                    )
                )
            }
            return WirdMarkResult(
                added = false,
                justReachedGoal = false,
                completedCount = syncedCompleted.size,
                targetCount = target
            )
        }

        val wasGoalDone = baseSession.completedUids.size >= target
        val updatedCompleted = baseSession.completedUids + hadithUid
        val isGoalDoneNow = updatedCompleted.size >= target
        val updatedQueue = if (hadithUid in baseSession.hadithUids) {
            baseSession.hadithUids
        } else {
            baseSession.hadithUids + hadithUid
        }

        persistSession(
            baseSession.copy(
                targetCount = target,
                hadithUids = updatedQueue,
                completedUids = updatedCompleted,
                goalCompleted = isGoalDoneNow
            )
        )

        val newEntry = WirdReadEntry(
            hadithUid = hadithUid,
            collectionId = collectionId,
            collectionName = collectionName,
            dateKey = dateKey,
            timestamp = timestamp
        )
        persistHistory(listOf(newEntry) + history)

        return WirdMarkResult(
            added = true,
            justReachedGoal = !wasGoalDone && isGoalDoneNow,
            completedCount = updatedCompleted.size,
            targetCount = target
        )
    }

    fun isGoalCompletedToday(dateKey: String = todayDateKey()): Boolean {
        val target = _configFlow.value.dailyTarget.coerceIn(1, 200)
        val cur = _sessionFlow.value
        if (cur.dateKey == dateKey && cur.completedUids.size >= target) return true
        val historyCountToday = _historyFlow.value
            .asSequence()
            .filter { it.dateKey == dateKey }
            .map { it.hadithUid }
            .distinct()
            .count()
        return historyCountToday >= target
    }

    fun getReadUidsExcludingToday(todayKey: String = todayDateKey()): Set<String> {
        return _historyFlow.value
            .asSequence()
            .filter { it.dateKey != todayKey }
            .map { it.hadithUid }
            .toSet()
    }

    fun mergeExternalEntries(entries: List<WirdReadEntry>) {
        if (entries.isEmpty()) return
        persistHistory(_historyFlow.value + entries)
    }

    fun computeStats(todayKey: String = todayDateKey()): WirdStatsSummary {
        val history = _historyFlow.value
        val target = _configFlow.value.dailyTarget.coerceIn(1, 200)

        if (history.isEmpty()) {
            val empty7 = (-6..0).map { offset ->
                val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offset) }
                WirdDayPoint(
                    dateKey = dateFormat().format(cal.time),
                    label = arabicShortDay(cal),
                    count = 0,
                    metGoal = false
                )
            }
            return WirdStatsSummary(last7Days = empty7)
        }

        val dailyUidSets = mutableMapOf<String, MutableSet<String>>()
        history.forEach { entry ->
            dailyUidSets.getOrPut(entry.dateKey) { mutableSetOf() }.add(entry.hadithUid)
        }
        val dailyCounts = dailyUidSets.mapValues { it.value.size }
        val completedDates = dailyCounts.filterValues { it >= target }.keys

        val todayRead = dailyCounts[todayKey] ?: 0
        val totalRead = history.distinctBy { "${it.dateKey}|${it.hadithUid}" }.size

        val fmt = dateFormat()
        val last7Keys = (-6..0).map { offset ->
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offset) }
            val key = fmt.format(cal.time)
            WirdDayPoint(
                dateKey = key,
                label = arabicShortDay(cal),
                count = dailyCounts[key] ?: 0,
                metGoal = (dailyCounts[key] ?: 0) >= target
            )
        }
        val weekRead = last7Keys.sumOf { it.count }

        val monthKeys = (-29..0).map { dateKeyOffset(it) }.toSet()
        val monthRead = dailyCounts.filterKeys { it in monthKeys }.values.sum()

        val activeDays = dailyCounts.size.coerceAtLeast(1)
        val dailyAverage = totalRead.toFloat() / activeDays.toFloat()

        // Current streak: consecutive days with completed goal (allowing today not yet finished if yesterday was completed)
        var currentStreak = 0
        val streakCal = Calendar.getInstance()
        val startOffset = if (todayKey in completedDates) 0 else -1
        streakCal.add(Calendar.DAY_OF_YEAR, startOffset)
        while (true) {
            val k = fmt.format(streakCal.time)
            if (k in completedDates) {
                currentStreak++
                streakCal.add(Calendar.DAY_OF_YEAR, -1)
            } else {
                break
            }
        }

        // Longest streak across all recorded completed dates
        val sortedCompleted = completedDates.sorted()
        var longestStreak = 0
        var run = 0
        var prevCal: Calendar? = null
        for (dateStr in sortedCompleted) {
            val parsed = try { fmt.parse(dateStr) } catch (_: Exception) { null } ?: continue
            val c = Calendar.getInstance().apply { time = parsed }
            if (prevCal != null) {
                val expected = (prevCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
                if (fmt.format(expected.time) == dateStr) {
                    run++
                } else {
                    run = 1
                }
            } else {
                run = 1
            }
            if (run > longestStreak) longestStreak = run
            prevCal = c
        }

        return WirdStatsSummary(
            totalRead = totalRead,
            todayRead = todayRead,
            weekRead = weekRead,
            monthRead = monthRead,
            dailyAverage = dailyAverage,
            currentStreak = currentStreak,
            longestStreak = longestStreak,
            completedDateKeys = completedDates,
            dailyCounts = dailyCounts,
            last7Days = last7Keys
        )
    }
}
