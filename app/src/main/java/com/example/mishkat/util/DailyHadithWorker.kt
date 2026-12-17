package com.example.mishkat.util

import android.content.Context
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.mishkat.data.local.ExtendedStorage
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
        if (!storage.getNotificationsEnabled()) {
            return Result.success()
        }
        val repository = HadithRepository(applicationContext)
        val searchEngine = SearchEngine(applicationContext)
        val lastUid = storage.prefsFlow.value.lastRandomHadithUid
        val exclude = if (lastUid != null) setOf(lastUid) else emptySet()
        val (hadith, source) = searchEngine.getRandomHadith(exclude, repository)

        NotificationHelper.showHadithNotification(
            context = applicationContext,
            title = "ورد الحديث اليومي · مِشكاة",
            hadithText = hadith.fullText,
            narrator = hadith.cleanNarrator,
            source = source,
            hadithId = hadith.uniqueId
        )
        storage.setLastRandomHadithUid(hadith.uniqueId)
        return Result.success()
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

    fun scheduleDaily(context: Context, hour: Int, minute: Int) {
        val workManager = getWorkManagerOrNull(context) ?: return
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
        val delayMillis = (target.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)

        val request = PeriodicWorkRequestBuilder<DailyHadithWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .build()

        workManager.enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancelDaily(context: Context) {
        getWorkManagerOrNull(context)?.cancelUniqueWork(WORK_NAME)
    }
}
