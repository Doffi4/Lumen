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
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.lumen.app.LumenApp
import com.lumen.app.MainActivity
import com.lumen.app.R
import com.lumen.app.data.provider.cherkasy.CherkasyScheduleParser
import com.lumen.app.domain.model.CurrentPowerStatus
import com.lumen.app.domain.model.OutageSlot
import com.lumen.app.domain.model.PowerState
import com.lumen.app.domain.model.QueueId
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.format.DateTimeFormatter

class LumenTimelineWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as LumenApp
        val settings = app.container.repository.settings.first()
        val snapshot = app.container.repository.snapshot.first()
        val now = System.currentTimeMillis()
        val zonedNow = Instant.ofEpochMilli(now).atZone(CherkasyScheduleParser.KYIV_ZONE)
        val status = app.container.repository.computeStatus(snapshot, settings.selectedQueue, now)
        val todaySlots = app.container.repository
            .dayFor(snapshot, zonedNow.toLocalDate())
            ?.slotsFor(settings.selectedQueue)
            .orEmpty()

        provideContent {
            GlanceTheme {
                TimelineWidgetContent(
                    context = context,
                    status = status,
                    queue = settings.selectedQueue,
                    todaySlots = todaySlots,
                    currentHour = zonedNow.hour,
                    nowMillis = now,
                )
            }
        }
    }
}

@Composable
private fun TimelineWidgetContent(
    context: Context,
    status: CurrentPowerStatus,
    queue: QueueId,
    todaySlots: List<OutageSlot>,
    currentHour: Int,
    nowMillis: Long,
) {
    val bgColor = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF1D1E21))
    val trackColor = ColorProvider(day = Color(0xFFECEEF2), night = Color(0xFF282A2E))
    val offBlockColor = ColorProvider(day = Color(0xFFC96057), night = Color(0xFFC26B64))
    val nowColor = ColorProvider(day = Color(0xFF16181C), night = Color(0xFFEEEFF1))
    val textPrimary = ColorProvider(day = Color(0xFF16181C), night = Color(0xFFEEEFF1))
    val textSecondary = ColorProvider(day = Color(0xFF666B73), night = Color(0xFF94989F))

    val statusText = when (status.state) {
        PowerState.POWER_ON -> context.getString(R.string.status_power_on)
        PowerState.POWER_OFF -> context.getString(R.string.status_power_off)
        PowerState.UNKNOWN -> context.getString(R.string.status_unknown)
    }

    val next = status.nextTransition
    val headline = if (next != null) {
        val remMin = ((next.atMillis - nowMillis).coerceAtLeast(0L) + 59_999L) / 60_000L
        val h = remMin / 60
        val m = remMin % 60
        val remStr = when {
            h > 0 && m > 0 -> "${h}г ${m}хв"
            h > 0 -> "${h}г"
            else -> "${m}хв"
        }
        "$statusText · $remStr"
    } else {
        statusText
    }

    val subText = if (next != null) {
        val timeStr = Instant.ofEpochMilli(next.atMillis)
            .atZone(CherkasyScheduleParser.KYIV_ZONE)
            .format(TIMELINE_TIME_FMT)
        if (next.targetState == PowerState.POWER_OFF) {
            context.getString(R.string.next_off_at, timeStr)
        } else {
            context.getString(R.string.next_on_at, timeStr)
        }
    } else {
        context.getString(R.string.no_more_outages)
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
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = headline,
                    style = TextStyle(
                        color = textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    text = subText,
                    style = TextStyle(
                        color = textSecondary,
                        fontSize = 12.sp,
                    ),
                )
            }
            Text(
                text = queue.label,
                style = TextStyle(
                    color = textSecondary,
                    fontSize = 12.sp,
                ),
            )
            Spacer(GlanceModifier.width(8.dp))
            Text(
                text = "↻",
                style = TextStyle(
                    color = textSecondary,
                    fontSize = 16.sp,
                ),
                modifier = GlanceModifier
                    .clickable(actionRunCallback<RefreshWidgetAction>())
                    .padding(horizontal = 4.dp),
            )
        }

        Spacer(GlanceModifier.height(12.dp))

        // Clean continuous 24h bar (00..23)
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(14.dp)
                .cornerRadius(7.dp)
                .background(trackColor),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            for (hour in 0 until 24) {
                val hourStart = hour * 60
                val hourEnd = hourStart + 60
                val isOff = todaySlots.any { it.startMinute < hourEnd && it.endMinute > hourStart }
                val segColor = when {
                    hour == currentHour -> nowColor
                    isOff -> offBlockColor
                    else -> trackColor
                }
                Box(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .height(14.dp)
                        .background(segColor),
                ) {}
            }
        }

        Spacer(GlanceModifier.height(6.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            listOf("00", "06", "12", "18", "24").forEachIndexed { idx, label ->
                Text(
                    text = label,
                    style = TextStyle(
                        color = textSecondary,
                        fontSize = 10.sp,
                    ),
                    modifier = if (idx < 4) GlanceModifier.defaultWeight() else GlanceModifier,
                )
            }
        }
    }
}

class LumenTimelineWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LumenTimelineWidget()
}

private val TIMELINE_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
