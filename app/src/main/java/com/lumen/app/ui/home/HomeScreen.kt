package com.lumen.app.ui.home

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.PowerOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumen.app.R
import com.lumen.app.data.provider.cherkasy.CherkasyScheduleParser
import com.lumen.app.data.repository.ScheduleRepository
import com.lumen.app.data.storage.UserSettings
import com.lumen.app.domain.model.CurrentPowerStatus
import com.lumen.app.domain.model.OutageSlot
import com.lumen.app.domain.model.PowerState
import com.lumen.app.domain.model.QueueId
import com.lumen.app.domain.model.ScheduleSnapshot
import com.lumen.app.ui.theme.JetBrainsMonoFamily
import com.lumen.app.ui.theme.LumenColors
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    repository: ScheduleRepository,
    snapshot: ScheduleSnapshot?,
    settings: UserSettings,
    isRefreshing: Boolean,
    errorMessage: String?,
    showPromotedHint: Boolean,
    onRefresh: () -> Unit,
    onSelectQueue: (QueueId) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPromotedSettings: () -> Unit,
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    var selectedDayTab by remember { mutableIntStateOf(0) } // 0 = today, 1 = tomorrow
    var showRawSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val zone = CherkasyScheduleParser.KYIV_ZONE
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val displayDate = if (selectedDayTab == 0) today else today.plusDays(1)
    val daySchedule = repository.dayFor(snapshot, displayDate)
    val slots = daySchedule?.slotsFor(settings.selectedQueue).orEmpty()
    val status = repository.computeStatus(snapshot, settings.selectedQueue, nowMillis)
    val nowMinute = Instant.ofEpochMilli(nowMillis).atZone(zone).let { it.hour * 60 + it.minute }

    val activePresetName = settings.presets.firstOrNull { it.queue == settings.selectedQueue }?.name
    val locationLabel = if (activePresetName != null) {
        "$activePresetName · ${settings.selectedQueue.label}"
    } else {
        stringResource(R.string.queue_prefix, settings.selectedQueue.label)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "topbar") {
                    CalmTopBar(
                        locationLabel = locationLabel,
                        isRefreshing = isRefreshing,
                        onOpenQueuePicker = { showQueueSheet = true },
                        onRefresh = onRefresh,
                        onOpenSettings = onOpenSettings,
                    )
                }

                if (snapshot?.emergency?.isActive == true) {
                    item(key = "emergency") {
                        EmergencyBanner(text = snapshot.emergency.text)
                    }
                }

                if (showPromotedHint) {
                    item(key = "promoted_hint") {
                        PromotedIslandHintCard(onClick = onOpenPromotedSettings)
                    }
                }

                if (errorMessage != null) {
                    item(key = "error") {
                        Text(
                            text = stringResource(R.string.error_refresh, errorMessage),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                item(key = "hero") {
                    HeroStatusCard(
                        context = context,
                        status = status,
                        todaySlots = repository.dayFor(snapshot, today)?.slotsFor(settings.selectedQueue).orEmpty(),
                        nowMinute = nowMinute,
                        nowMillis = nowMillis,
                        leadMinutes = settings.islandLeadMinutes,
                    )
                }

                item(key = "timeline") {
                    CalmTimelineCard(
                        selectedDayTab = selectedDayTab,
                        onSelectTab = { selectedDayTab = it },
                        slots = slots,
                        nowMinute = if (selectedDayTab == 0) nowMinute else null,
                        hasSchedule = daySchedule != null,
                    )
                }

                item(key = "slots_group") {
                    if (daySchedule == null) {
                        EmptyText(stringResource(R.string.no_schedule_for_day))
                    } else if (slots.isEmpty()) {
                        EmptyText(stringResource(R.string.no_outages_for_queue, settings.selectedQueue.label))
                    } else {
                        GroupedScheduleCard(
                            context = context,
                            slots = slots,
                            nowMinute = if (selectedDayTab == 0) nowMinute else null,
                        )
                    }
                }

                if (snapshot != null) {
                    item(key = "footer") {
                        val updatedStr = Instant.ofEpochMilli(snapshot.updatedAtMillis)
                            .atZone(zone)
                            .format(TIME_FMT)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.updated_at, updatedStr),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            )
                            if (daySchedule != null) {
                                Text(
                                    text = stringResource(R.string.view_raw_post),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showRawSheet = true }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.select_queue_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )

                if (settings.presets.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        settings.presets.forEach { preset ->
                            FilterChip(
                                selected = settings.selectedQueue == preset.queue,
                                onClick = {
                                    onSelectQueue(preset.queue)
                                    showQueueSheet = false
                                },
                                label = { Text("${preset.name} · ${preset.queue.label}") },
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 28.dp),
                ) {
                    QueueId.entries.forEach { q ->
                        FilterChip(
                            selected = settings.selectedQueue == q,
                            onClick = {
                                onSelectQueue(q)
                                showQueueSheet = false
                            },
                            label = {
                                Text(
                                    text = q.label,
                                    fontFamily = JetBrainsMonoFamily,
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    if (showRawSheet && daySchedule != null) {
        ModalBottomSheet(
            onDismissRequest = { showRawSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.region_cherkasy),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = daySchedule.rawText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 32.dp),
                )
            }
        }
    }
}

@Composable
private fun CalmTopBar(
    locationLabel: String,
    isRefreshing: Boolean,
    onOpenQueuePicker: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onOpenQueuePicker),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                ) {
                    Text(
                        text = locationLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isRefreshing, onClick = onRefresh),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.widget_tap_refresh),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenSettings),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroStatusCard(
    context: Context,
    status: CurrentPowerStatus,
    todaySlots: List<OutageSlot>,
    nowMinute: Int,
    nowMillis: Long,
    leadMinutes: Int,
) {
    val isDark = isSystemInDarkTheme()
    val accent = when (status.state) {
        PowerState.POWER_ON -> if (isDark) LumenColors.OnAccentDark else LumenColors.OnAccentLight
        PowerState.POWER_OFF -> if (isDark) LumenColors.OffAccentDark else LumenColors.OffAccentLight
        PowerState.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val ringTrack = MaterialTheme.colorScheme.surfaceContainerHigh

    // Compute current continuous window (power-on gap or active outage) for the progress ring.
    val (windowStartMin, windowEndMin) = remember(status.state, todaySlots, nowMinute) {
        when (status.state) {
            PowerState.POWER_OFF -> {
                val active = status.currentSlot
                if (active != null) active.startMinute to active.endMinute else 0 to 1440
            }
            PowerState.POWER_ON -> {
                val prevEnd = todaySlots.lastOrNull { it.endMinute <= nowMinute }?.endMinute ?: 0
                val nextStart = todaySlots.firstOrNull { it.startMinute > nowMinute }?.startMinute ?: 1440
                prevEnd to nextStart
            }
            PowerState.UNKNOWN -> 0 to 1440
        }
    }
    val windowDuration = (windowEndMin - windowStartMin).coerceAtLeast(1)
    val windowProgress = ((nowMinute - windowStartMin).toFloat() / windowDuration.toFloat()).coerceIn(0f, 1f)
    val windowText = "${OutageSlot.formatMinute(windowStartMin)} – ${OutageSlot.formatMinute(windowEndMin)}"

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accent),
                        )
                        Text(
                            text = when (status.state) {
                                PowerState.POWER_ON -> stringResource(R.string.status_power_on)
                                PowerState.POWER_OFF -> stringResource(R.string.status_power_off)
                                PowerState.UNKNOWN -> stringResource(R.string.status_unknown)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = accent,
                        )
                    }

                    val next = status.nextTransition
                    if (next != null) {
                        val remaining = (next.atMillis - nowMillis).coerceAtLeast(0L)
                        val targetTime = Instant.ofEpochMilli(next.atMillis)
                            .atZone(CherkasyScheduleParser.KYIV_ZONE)
                            .format(TIME_FMT)

                        Text(
                            text = formatCalmCountdown(context, remaining),
                            fontSize = 38.sp,
                            lineHeight = 42.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )

                        Text(
                            text = if (next.targetState == PowerState.POWER_OFF) {
                                stringResource(R.string.next_off_at, targetTime)
                            } else {
                                stringResource(R.string.next_on_at, targetTime)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.no_more_outages),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                // Current window progress ring
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(72.dp),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 6.dp.toPx()
                        val inset = strokePx / 2f
                        val arcSize = Size(size.width - strokePx, size.height - strokePx)
                        drawArc(
                            color = ringTrack,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round),
                        )
                        drawArc(
                            color = accent,
                            startAngle = -90f,
                            sweepAngle = (windowProgress * 360f).coerceAtLeast(8f),
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round),
                        )
                    }
                    Icon(
                        imageVector = if (status.state == PowerState.POWER_OFF) {
                            Icons.Outlined.PowerOff
                        } else {
                            Icons.Outlined.Bolt
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            // Bottom metadata strip inside Hero card
            val next = status.nextTransition
            val islandLabel = if (next != null) {
                val islandAtMillis = next.atMillis - leadMinutes * 60_000L
                val islandTime = Instant.ofEpochMilli(islandAtMillis)
                    .atZone(CherkasyScheduleParser.KYIV_ZONE)
                    .format(TIME_FMT)
                if (islandAtMillis > nowMillis) {
                    stringResource(R.string.island_at_note, islandTime)
                } else {
                    null
                }
            } else {
                null
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.current_window_label, windowText),
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (islandLabel != null) {
                    Text(
                        text = islandLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun CalmTimelineCard(
    selectedDayTab: Int,
    onSelectTab: (Int) -> Unit,
    slots: List<OutageSlot>,
    nowMinute: Int?,
    hasSchedule: Boolean,
) {
    val isDark = isSystemInDarkTheme()
    val offBlockColor = if (isDark) LumenColors.OffBlockDark else LumenColors.OffBlockLight
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val nowLineColor = MaterialTheme.colorScheme.onSurface

    val totalMinutes = slots.sumOf { it.durationMinutes }
    val hoursText = if (totalMinutes % 60 == 0) {
        "${totalMinutes / 60}"
    } else {
        String.format("%.1f", totalMinutes / 60.0)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        text = stringResource(R.string.tab_today),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (selectedDayTab == 0) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selectedDayTab == 0) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectTab(0) }
                            .padding(vertical = 2.dp),
                    )
                    Text(
                        text = stringResource(R.string.tab_tomorrow),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (selectedDayTab == 1) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selectedDayTab == 1) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectTab(1) }
                            .padding(vertical = 2.dp),
                    )
                }

                if (hasSchedule) {
                    Text(
                        text = stringResource(R.string.outage_total_hours, hoursText),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clip(RoundedCornerShape(12.dp)),
            ) {
                drawRoundRect(
                    color = trackColor,
                    size = Size(size.width, size.height),
                    cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                )
                for (slot in slots) {
                    val left = (slot.startMinute / 1440f) * size.width
                    val right = (slot.endMinute / 1440f) * size.width
                    drawRoundRect(
                        color = offBlockColor,
                        topLeft = Offset(left, 0f),
                        size = Size((right - left).coerceAtLeast(3f), size.height),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    )
                }
                if (nowMinute != null) {
                    val x = (nowMinute / 1440f) * size.width
                    drawLine(
                        color = nowLineColor,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 2.5.dp.toPx(),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf("00:00", "06:00", "12:00", "18:00", "24:00").forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupedScheduleCard(
    context: Context,
    slots: List<OutageSlot>,
    nowMinute: Int?,
) {
    val isDark = isSystemInDarkTheme()
    val nextSlot = if (nowMinute != null) slots.firstOrNull { it.startMinute > nowMinute } else null
    val activeTint = if (isDark) LumenColors.OffTintDark else LumenColors.OffTintLight
    val nextTint = if (isDark) LumenColors.OnTintDark.copy(alpha = 0.55f) else LumenColors.OnTintLight
    val activeAccent = if (isDark) LumenColors.OffAccentDark else LumenColors.OffAccentLight
    val nextAccent = if (isDark) LumenColors.OnAccentDark else LumenColors.OnAccentLight

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            slots.forEachIndexed { idx, slot ->
                val isActive = nowMinute != null && nowMinute in slot.startMinute until slot.endMinute
                val isNext = !isActive && slot == nextSlot
                val isPast = nowMinute != null && slot.endMinute <= nowMinute

                val rowBg = when {
                    isActive -> activeTint
                    isNext -> nextTint
                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                }
                val timeColor = when {
                    isPast -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    else -> MaterialTheme.colorScheme.onSurface
                }

                val note = when {
                    isActive && nowMinute != null -> {
                        val elapsedMin = (nowMinute - slot.startMinute).coerceAtLeast(1)
                        stringResource(R.string.slot_active_note, formatDurationMinutes(context, elapsedMin))
                    }
                    isNext -> stringResource(R.string.slot_next_note)
                    else -> null
                }

                val durLabel = formatDurationMinutes(context, slot.durationMinutes)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(if (isActive || isNext) 18.dp else 0.dp))
                        .background(rowBg)
                        .padding(horizontal = 18.dp, vertical = 15.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = slot.format(),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = if (isActive || isNext) FontWeight.Medium else FontWeight.Normal,
                            ),
                            color = timeColor,
                        )
                        if (note != null) {
                            Text(
                                text = note,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isActive) activeAccent else nextAccent,
                            )
                        }
                    }

                    Text(
                        text = durLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isPast) {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                val nextIsHighlighted = idx + 1 < slots.size && run {
                    val s = slots[idx + 1]
                    (nowMinute != null && nowMinute in s.startMinute until s.endMinute) || s == nextSlot
                }
                if (idx < slots.lastIndex && !isActive && !isNext && !nextIsHighlighted) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmergencyBanner(text: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = stringResource(R.string.emergency_banner_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = text.lineSequence().firstOrNull().orEmpty().take(180),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

@Composable
private fun PromotedIslandHintCard(onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.live_updates_hint_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.live_updates_hint_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onClick) {
                Text(stringResource(R.string.open_settings))
            }
        }
    }
}

@Composable
private fun EmptyText(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private fun formatCalmCountdown(context: Context, millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    if (totalSeconds < 5 * 60) {
        val m = (totalSeconds / 60).toInt()
        val s = (totalSeconds % 60).toInt()
        return context.getString(R.string.duration_ms, m, s)
    }
    val totalMinutes = ((totalSeconds + 59) / 60).toInt()
    return formatDurationMinutes(context, totalMinutes)
}

private fun formatDurationMinutes(context: Context, totalMinutes: Int): String {
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return when {
        h > 0 && m > 0 -> context.getString(R.string.duration_hm, h, m)
        h > 0 -> context.getString(R.string.duration_h, h)
        else -> context.getString(R.string.duration_m, m)
    }
}
