package com.lumen.app.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.lumen.app.MainActivity
import com.lumen.app.R
import com.lumen.app.domain.model.PowerState
import com.lumen.app.domain.model.QueueId
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class LiveUpdateManager(private val context: Context) {

    private val nm: NotificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ensureChannels() {
        val islandChannel = NotificationChannel(
            CHANNEL_ISLAND,
            context.getString(R.string.channel_island_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.channel_island_desc)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }

        val updatesChannel = NotificationChannel(
            CHANNEL_UPDATES,
            context.getString(R.string.channel_updates_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.channel_updates_desc)
        }

        nm.createNotificationChannel(islandChannel)
        nm.createNotificationChannel(updatesChannel)
    }

    fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    fun canPostPromotedIsland(): Boolean {
        return if (Build.VERSION.SDK_INT >= 36) {
            nm.canPostPromotedNotifications()
        } else {
            false
        }
    }

    fun openPromotedSettingsIntent(): Intent {
        return if (Build.VERSION.SDK_INT >= 36) {
            Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun showCountdownIsland(
        targetState: PowerState,
        targetAtMillis: Long,
        leadMinutes: Int,
        queue: QueueId,
        zoneId: ZoneId,
    ) {
        if (!canPostNotifications()) return
        ensureChannels()

        val now = System.currentTimeMillis()
        val remainingMillis = (targetAtMillis - now).coerceAtLeast(0L)
        if (remainingMillis == 0L) {
            dismissIsland()
            return
        }

        val remainingMin = ((remainingMillis + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        val totalMin = leadMinutes.coerceAtLeast(remainingMin)
        val elapsedMin = (totalMin - remainingMin).coerceIn(0, totalMin)
        val targetTimeStr = Instant.ofEpochMilli(targetAtMillis)
            .atZone(zoneId)
            .format(TIME_FORMATTER)

        val isTurningOff = targetState == PowerState.POWER_OFF
        val accentArgb = if (isTurningOff) 0xFFE5BA6B.toInt() else 0xFFD57C74.toInt()
        val title = if (isTurningOff) {
            context.getString(R.string.island_title_off, targetTimeStr)
        } else {
            context.getString(R.string.island_title_on, targetTimeStr)
        }
        val subtitle = context.getString(R.string.island_subtitle, queue.label)
        val shortChip = context.getString(R.string.island_short_min, remainingMin)
        val iconRes = if (isTurningOff) R.drawable.ic_bolt_off else R.drawable.ic_bolt_on

        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = if (Build.VERSION.SDK_INT >= 36) {
            val segment = Notification.ProgressStyle.Segment(totalMin).setColor(accentArgb)
            val style = Notification.ProgressStyle()
                .setProgress(elapsedMin)
                .addProgressSegment(segment)

            Notification.Builder(context, CHANNEL_ISLAND)
                .setSmallIcon(iconRes)
                .setColor(accentArgb)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setWhen(targetAtMillis)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setShortCriticalText(shortChip)
                .addExtras(Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })
                .setStyle(style)
                .setTimeoutAfter(remainingMillis + 5_000L)
                .build()
        } else {
            NotificationCompat.Builder(context, CHANNEL_ISLAND)
                .setSmallIcon(iconRes)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setWhen(targetAtMillis)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setProgress(totalMin, elapsedMin, false)
                .setTimeoutAfter(remainingMillis + 5_000L)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
        }

        nm.notify(NOTIF_ID_ISLAND, notification)
    }

    fun dismissIsland() {
        nm.cancel(NOTIF_ID_ISLAND)
    }

    @SuppressLint("MissingPermission")
    fun showScheduleChangedAlert(queue: QueueId) {
        if (!canPostNotifications()) return
        ensureChannels()

        val contentIntent = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_bolt_on)
            .setContentTitle(context.getString(R.string.notif_schedule_changed_title))
            .setContentText(context.getString(R.string.notif_schedule_changed_body, queue.label))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        nm.notify(NOTIF_ID_SCHEDULE_UPDATE, notif)
    }

    @SuppressLint("MissingPermission")
    fun showEmergencyAlert(text: String) {
        if (!canPostNotifications()) return
        ensureChannels()

        val contentIntent = PendingIntent.getActivity(
            context,
            2,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val preview = text.lineSequence().firstOrNull()?.take(140).orEmpty()
        val notif = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_bolt_off)
            .setContentTitle(context.getString(R.string.notif_emergency_title))
            .setContentText(preview)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.take(500)))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        nm.notify(NOTIF_ID_EMERGENCY, notif)
    }

    companion object {
        const val CHANNEL_ISLAND = "lumen_live_island"
        const val CHANNEL_UPDATES = "lumen_schedule_updates"
        private const val NOTIF_ID_ISLAND = 1001
        private const val NOTIF_ID_SCHEDULE_UPDATE = 1002
        private const val NOTIF_ID_EMERGENCY = 1003
        private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}
