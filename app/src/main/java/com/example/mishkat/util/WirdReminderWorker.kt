package com.example.mishkat.util

import android.content.Context
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.mishkat.data.local.ExtendedStorage
import com.example.mishkat.data.local.WirdStorage
import java.util.Calendar
import java.util.concurrent.TimeUnit

class WirdReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val wirdStorage = WirdStorage(applicationContext)
        val appStorage = ExtendedStorage(applicationContext)
        val cfg = wirdStorage.configFlow.value

        if (!shouldSendReminder(cfg.reminderEnabled, appStorage.getNotificationsEnabled(), wirdStorage.isGoalCompletedToday())) {
            return Result.success()
        }

        NotificationHelper.showWirdReminderNotification(applicationContext)
        return Result.success()
    }

    companion object {
        fun shouldSendReminder(
            wirdReminderEnabled: Boolean,
            appNotificationsEnabled: Boolean,
            goalCompletedToday: Boolean
        ): Boolean {
            return wirdReminderEnabled && appNotificationsEnabled && !goalCompletedToday
        }
    }
}

object WirdReminderScheduler {
    private const val WORK_NAME = "mishkat_wird_daily_reminder"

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

    internal fun computeInitialDelayMillis(hour: Int, minute: Int): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (before(now) || timeInMillis == now.timeInMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return (target.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)
    }

    fun schedule(context: Context, hour: Int, minute: Int) {
        val workManager = getWorkManagerOrNull(context) ?: return
        try {
            val request = PeriodicWorkRequestBuilder<WirdReminderWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(computeInitialDelayMillis(hour, minute), TimeUnit.MILLISECONDS)
                .build()
            workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        } catch (e: Exception) {
            android.util.Log.e("WirdReminderScheduler", "Failed to schedule wird reminder", e)
        }
    }

    fun cancel(context: Context) {
        try {
            getWorkManagerOrNull(context)?.cancelUniqueWork(WORK_NAME)
        } catch (e: Exception) {
            android.util.Log.e("WirdReminderScheduler", "Failed to cancel wird reminder", e)
        }
    }
}
