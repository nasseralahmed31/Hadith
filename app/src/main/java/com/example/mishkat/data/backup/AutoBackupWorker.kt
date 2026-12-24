package com.example.mishkat.data.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.mishkat.data.local.userdb.AutoBackupConfig
import com.example.mishkat.data.local.userdb.BackupScope
import com.example.mishkat.data.local.userdb.UserDataRepository
import java.util.concurrent.TimeUnit

class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val repo = UserDataRepository(applicationContext)
            val cfg = repo.autoBackupConfigFlow.value
            if (!cfg.enabled) return Result.success()
            val manager = BackupManager(applicationContext, repo)
            manager.createInternalBackup(scope = BackupScope.ALL, isAuto = true)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

object AutoBackupScheduler {
    private const val UNIQUE_WORK_NAME = "mishkat_auto_backup_work"

    fun syncSchedule(context: Context, config: AutoBackupConfig) {
        val wm = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
        if (!config.enabled) {
            wm.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        val interval = config.intervalDays.coerceIn(1, 30).toLong()
        val req = PeriodicWorkRequestBuilder<AutoBackupWorker>(interval, TimeUnit.DAYS)
            .build()
        wm.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            req
        )
    }
}
