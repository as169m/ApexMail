package com.example.apexmail.core.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.apexmail.ApexMailApplication
import java.util.concurrent.TimeUnit

class ApexBackgroundSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ApexMailApplication ?: return Result.success()
        app.container.syncEngine.syncAllEnabledAccounts()
        return Result.success()
    }
}

class ScheduledEmailWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ApexMailApplication ?: return Result.success()
        app.container.syncEngine.processDueScheduledEmails()
        app.container.syncEngine.processOutboxQueue()
        return Result.success()
    }
}

class ApexWorkScheduler(private val context: Context) {

    fun schedulePeriodicSync(intervalMinutes: Int) {
        val safeMinutes = intervalMinutes.coerceAtLeast(15).toLong()
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<ApexBackgroundSyncWorker>(safeMinutes, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_SYNC,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun scheduleDelayedSend(delayMillis: Long): String {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<ScheduledEmailWorker>()
            .setInitialDelay(delayMillis.coerceAtLeast(1_000L), TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueue(request)
        return request.id.toString()
    }

    companion object {
        private const val UNIQUE_PERIODIC_SYNC = "apex_mail_periodic_sync"
    }
}
