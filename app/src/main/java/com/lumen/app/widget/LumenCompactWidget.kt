package com.lumen.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.lumen.app.LumenApp
import com.lumen.app.MainActivity
import com.lumen.app.R
import com.lumen.app.data.provider.cherkasy.CherkasyScheduleParser
import com.lumen.app.domain.model.CurrentPowerStatus
import com.lumen.app.domain.model.PowerState
import com.lumen.app.domain.model.QueueId
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.format.DateTimeFormatter

class LumenCompactWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as LumenApp
        val settings = app.container.repository.settings.first()
        val snapshot = app.container.repository.snapshot.first()
        val now = System.currentTimeMillis()
        val status = app.container.repository.computeStatus(snapshot, settings.selectedQueue, now)

        provideContent {
            GlanceTheme {
                CompactWidgetContent(
                    context = context,
                    status = status,
                    queue = settings.selectedQueue,
                    nowMillis = now,
                )
            }
        }
    }
}

@Composable
private fun CompactWidgetContent(
    context: Context,
    status: CurrentPowerStatus,
    queue: QueueId,
    nowMillis: Long,
) {
    val bgColor = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF1D1E21))
    val textPrimary = ColorProvider(day = Color(0xFF16181C), night = Color(0xFFEEEFF1))
    val textSecondary = ColorProvider(day = Color(0xFF666B73), night = Color(0xFF94989F))
    val accentColor = when (status.state) {
        PowerState.POWER_OFF -> ColorProvider(day = Color(0xFFB1473F), night = Color(0xFFD57C74))
        else -> ColorProvider(day = Color(0xFF9A6818), night = Color(0xFFE5BA6B))
    }

    val statusText = when (status.state) {
        PowerState.POWER_ON -> context.getString(R.string.status_power_on)
        PowerState.POWER_OFF -> context.getString(R.string.status_power_off)
        PowerState.UNKNOWN -> context.getString(R.string.status_unknown)
    }

    val next = status.nextTransition
    val bigTime = if (next != null) {
        val remMin = ((next.atMillis - nowMillis).coerceAtLeast(0L) + 59_999L) / 60_000L
        val h = remMin / 60
        val m = remMin % 60
        when {
            h > 0 && m > 0 -> "${h}г ${m}хв"
            h > 0 -> "${h}г"
            else -> "${m}хв"
        }
    } else {
        "—"
    }

    val subLine = if (next != null) {
        val timeStr = Instant.ofEpochMilli(next.atMillis)
            .atZone(CherkasyScheduleParser.KYIV_ZONE)
            .format(WIDGET_TIME_FMT)
        "До $timeStr · ${queue.label}"
    } else {
        context.getString(R.string.queue_prefix, queue.label)
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(26.dp)
            .background(bgColor)
            .clickable(actionStartActivity<MainActivity>())
            .padding(16.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            Box(
                modifier = GlanceModifier
                    .size(7.dp)
                    .cornerRadius(4.dp)
                    .background(accentColor),
            ) {}
            Spacer(GlanceModifier.width(6.dp))
            Text(
                text = statusText,
                style = TextStyle(
                    color = accentColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = GlanceModifier.defaultWeight(),
            )
            Text(
                text = "↻",
                style = TextStyle(
                    color = textSecondary,
                    fontSize = 15.sp,
                ),
                modifier = GlanceModifier
                    .clickable(actionRunCallback<RefreshWidgetAction>())
                    .padding(horizontal = 4.dp),
            )
        }
        Spacer(GlanceModifier.height(6.dp))
        Text(
            text = bigTime,
            style = TextStyle(
                color = textPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(GlanceModifier.height(2.dp))
        Text(
            text = subLine,
            style = TextStyle(
                color = textSecondary,
                fontSize = 12.sp,
            ),
        )
    }
}

class LumenCompactWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LumenCompactWidget()
}

private val WIDGET_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
