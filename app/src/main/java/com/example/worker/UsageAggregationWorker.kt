package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.RewindApplication
import com.example.util.PermissionHelper
import com.example.widget.RewindWidgetUpdater
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class UsageAggregationWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return runCatching {
            val app = applicationContext as? RewindApplication ?: return Result.success()
            val repo = app.container.repository
            val prefs = repo.preferencesFlow.first()
            if (!prefs.demoModeEnabled && PermissionHelper.hasUsageStatsPermission(applicationContext)) {
                repo.syncLiveUsage(daysBack = 10)
            }
            RewindWidgetUpdater.updateAll(applicationContext)
            Result.success()
        }.getOrElse { Result.retry() }
    }

    companion object {
        private const val WORK_NAME = "rewind_periodic_usage_aggregation"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UsageAggregationWorker>(30, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
