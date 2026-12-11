package com.lumen.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lumen.app.LumenApp
import com.lumen.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class EventAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val app = context.applicationContext as LumenApp
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val settings = app.container.repository.settings.first()
                val snapshot = app.container.repository.snapshot.first()
                app.container.alarmScheduler.syncAlarmsAndIsland(snapshot, settings)
                WidgetUpdater.updateAll(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
