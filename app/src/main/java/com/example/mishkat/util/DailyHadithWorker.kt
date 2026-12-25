package com.example.mishkat.util

import android.content.Context
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.mishkat.data.local.ExtendedStorage
import com.example.mishkat.data.local.NotificationScheduleRecord
import com.example.mishkat.data.repository.HadithRepository
import com.example.mishkat.data.search.SearchEngine
import java.util.Calendar
import java.util.concurrent.TimeUnit

class DailyHadithWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val storage = ExtendedStorage(applicationContext)
        val scheduleId = inputData.getString(KEY_SCHEDULE_ID)
        val mode = inputData.getString(KEY_MODE) ?: "random"
        val targetValue = inputData.getString(KEY_TARGET_VALUE) ?: ""

        if (scheduleId == null) {
            if (!storage.getNotificationsEnabled()) return Result.success()
        } else {
            val schedule = storage.scheduleFlow.value.find { it.id == scheduleId }
            if (schedule == null || !schedule.enabled) return Result.success()
        }

        val repository = HadithRepository(applicationContext)
        val searchEngine = SearchEngine(applicationContext)
        val lastUid = storage.prefsFlow.value.lastRandomHadithUid
        val exclude = if (lastUid != null) setOf(lastUid) else emptySet()
        val (hadith, source) = searchEngine.getFilteredRandomHadith(
            mode = mode,
            targetValue = targetValue,
            excludeUids = exclude,
            repository = repository
        )

        val title = when (mode) {
            "qudsi" -> "تذكير حديث قدسي · مِشكاة"
            "collection" -> "ورد $source · مِشكاة"
            "topic" -> "تذكير موضوعي · مِشكاة"
            else -> "ورد الحديث اليومي · مِشكاة"
        }

        NotificationHelper.showHadithNotification(
            context = applicationContext,
            title = title,
            hadithText = hadith.fullText,
            narrator = hadith.cleanNarrator,
            source = source,
            hadithId = hadith.uniqueId,
            notificationId = scheduleId?.hashCode() ?: 1001
        )
        storage.setLastRandomHadithUid(hadith.uniqueId)
        return Result.success()
    }

    companion object {
        const val KEY_SCHEDULE_ID = "schedule_id"
        const val KEY_MODE = "mode"
        const val KEY_TARGET_VALUE = "target_value"
    }
}

object NotificationScheduler {
    private const val WORK_NAME = "mishkat_daily_hadith_work"

    private fun getWorkManagerOrNull(context: Context): WorkManager? {
        return try {
            WorkManager.getInstance(context)
        } catch (_: IllegalStateException) {
            try {
                WorkManager.initialize(
                    context.applicationContext,
                    Configuration.Builder().build()
                )
                WorkManager.getInstance(context)
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun computeDelayMillis(hour: Int, minute: Int): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (before(now)) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return (target.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)
    }

    fun scheduleDaily(context: Context, hour: Int, minute: Int) {
        val workManager = getWorkManagerOrNull(context) ?: return
        try {
            val request = PeriodicWorkRequestBuilder<DailyHadithWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(computeDelayMillis(hour, minute), TimeUnit.MILLISECONDS)
                .build()

            workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        } catch (e: Exception) {
            android.util.Log.e("NotificationScheduler", "Failed to schedule daily work", e)
        }
    }

    fun cancelDaily(context: Context) {
        try {
            getWorkManagerOrNull(context)?.cancelUniqueWork(WORK_NAME)
        } catch (e: Exception) {
            android.util.Log.e("NotificationScheduler", "Failed to cancel daily work", e)
        }
    }

    fun scheduleReminder(context: Context, record: NotificationScheduleRecord) {
        val workManager = getWorkManagerOrNull(context) ?: return
        val uniqueName = "mishkat_reminder_${record.id}"
        try {
            if (!record.enabled) {
                workManager.cancelUniqueWork(uniqueName)
                return
            }
            val request = PeriodicWorkRequestBuilder<DailyHadithWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(computeDelayMillis(record.hour, record.minute), TimeUnit.MILLISECONDS)
                .setInputData(
                    workDataOf(
                        DailyHadithWorker.KEY_SCHEDULE_ID to record.id,
                        DailyHadithWorker.KEY_MODE to record.mode,
                        DailyHadithWorker.KEY_TARGET_VALUE to record.targetValue
                    )
                )
                .build()
            workManager.enqueueUniquePeriodicWork(
                uniqueName,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        } catch (e: Exception) {
            android.util.Log.e("NotificationScheduler", "Failed to schedule reminder $uniqueName", e)
        }
    }

    fun cancelReminder(context: Context, scheduleId: String) {
        try {
            getWorkManagerOrNull(context)?.cancelUniqueWork("mishkat_reminder_$scheduleId")
        } catch (e: Exception) {
            android.util.Log.e("NotificationScheduler", "Failed to cancel reminder $scheduleId", e)
        }
    }
}
