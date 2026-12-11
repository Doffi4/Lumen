package com.lumen.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.lumen.app.data.provider.cherkasy.CherkasyScheduleParser
import com.lumen.app.data.repository.ScheduleRepository
import com.lumen.app.data.storage.UserSettings
import com.lumen.app.domain.model.ScheduleSnapshot

class EventAlarmScheduler(
    private val context: Context,
    private val repository: ScheduleRepository,
    private val liveUpdateManager: LiveUpdateManager,
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun syncAlarmsAndIsland(
        snapshot: ScheduleSnapshot?,
        settings: UserSettings,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        cancelAll()
        val status = repository.computeStatus(snapshot, settings.selectedQueue, nowMillis)
        val next = status.nextTransition ?: run {
            liveUpdateManager.dismissIsland()
            return
        }

        val leadMillis = settings.islandLeadMinutes * 60_000L
        val islandStartAt = next.atMillis - leadMillis

        if (nowMillis >= islandStartAt && nowMillis < next.atMillis) {
            // Already inside the warning window — show the island right now.
            liveUpdateManager.showCountdownIsland(
                targetState = next.targetState,
                targetAtMillis = next.atMillis,
                leadMinutes = settings.islandLeadMinutes,
                queue = settings.selectedQueue,
                zoneId = CherkasyScheduleParser.KYIV_ZONE,
            )
        } else {
            liveUpdateManager.dismissIsland()
            if (islandStartAt > nowMillis) {
                scheduleExact(REQ_SHOW_ISLAND, ACTION_SHOW_ISLAND, islandStartAt)
            }
        }

        // Always wake up at the exact transition to refresh widgets and schedule the following event.
        if (next.atMillis > nowMillis) {
            scheduleExact(REQ_TRANSITION, ACTION_TRANSITION, next.atMillis + 1_000L)
        }
    }

    fun cancelAll() {
        alarmManager.cancel(buildPendingIntent(REQ_SHOW_ISLAND, ACTION_SHOW_ISLAND))
        alarmManager.cancel(buildPendingIntent(REQ_TRANSITION, ACTION_TRANSITION))
    }

    private fun scheduleExact(requestCode: Int, action: String, triggerAtMillis: Long) {
        val pi = buildPendingIntent(requestCode, action)
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        } else {
            // shortcut: falls back to inexact alarm if user revokes SCHEDULE_EXACT_ALARM; exact alarm permission is requested in manifest
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    private fun buildPendingIntent(requestCode: Int, action: String): PendingIntent {
        val intent = Intent(context, EventAlarmReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val ACTION_SHOW_ISLAND = "com.lumen.app.ACTION_SHOW_ISLAND"
        const val ACTION_TRANSITION = "com.lumen.app.ACTION_TRANSITION"
        private const val REQ_SHOW_ISLAND = 2001
        private const val REQ_TRANSITION = 2002
    }
}
