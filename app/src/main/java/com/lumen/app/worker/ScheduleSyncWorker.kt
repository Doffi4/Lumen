package com.lumen.app.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.lumen.app.LumenApp
import com.lumen.app.widget.WidgetUpdater
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class ScheduleSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as LumenApp
        val container = app.container
        val settings = container.repository.settings.first()

        val outcome = container.repository.refresh().getOrElse {
            return Result.retry()
        }

        if (outcome.scheduleChangedForActiveQueue && settings.notifyOnScheduleChange) {
            container.liveUpdateManager.showScheduleChangedAlert(settings.selectedQueue)
        }
        if (outcome.newActiveEmergency && settings.notifyOnEmergency) {
            outcome.snapshot.emergency?.let {
                container.liveUpdateManager.showEmergencyAlert(it.text)
            }
        }

        container.alarmScheduler.syncAlarmsAndIsland(outcome.snapshot, settings)
        WidgetUpdater.updateAll(applicationContext)
        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "lumen_schedule_sync"

        fun enqueuePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<ScheduleSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
