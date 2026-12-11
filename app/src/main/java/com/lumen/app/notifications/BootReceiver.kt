package com.lumen.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lumen.app.LumenApp
import com.lumen.app.worker.ScheduleSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        val pendingResult = goAsync()
        val app = context.applicationContext as LumenApp
        CoroutineScope(Dispatchers.Default).launch {
            try {
                ScheduleSyncWorker.enqueuePeriodic(context)
                val settings = app.container.repository.settings.first()
                val snapshot = app.container.repository.snapshot.first()
                app.container.alarmScheduler.syncAlarmsAndIsland(snapshot, settings)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
