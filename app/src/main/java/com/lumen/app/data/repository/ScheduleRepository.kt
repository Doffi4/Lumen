package com.lumen.app.data.repository

import com.lumen.app.data.provider.cherkasy.CherkasyScheduleParser
import com.lumen.app.data.storage.LumenStorage
import com.lumen.app.data.storage.UserSettings
import com.lumen.app.domain.model.CurrentPowerStatus
import com.lumen.app.domain.model.DaySchedule
import com.lumen.app.domain.model.NextTransition
import com.lumen.app.domain.model.PowerState
import com.lumen.app.domain.model.QueueId
import com.lumen.app.domain.model.SavedPreset
import com.lumen.app.domain.model.ScheduleSnapshot
import com.lumen.app.domain.provider.ScheduleProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class RefreshOutcome(
    val snapshot: ScheduleSnapshot,
    val scheduleChangedForActiveQueue: Boolean,
    val newActiveEmergency: Boolean,
)

class ScheduleRepository(
    private val provider: ScheduleProvider,
    private val storage: LumenStorage,
    private val zoneId: ZoneId = CherkasyScheduleParser.KYIV_ZONE,
) {
    val settings: Flow<UserSettings> = storage.settings
    val snapshot: Flow<ScheduleSnapshot?> = storage.cachedSnapshot

    suspend fun refresh(): Result<RefreshOutcome> {
        val currentSettings = storage.settings.first()
        val previousSnapshot = storage.cachedSnapshot.first()

        return provider.fetchLatest().map { fresh ->
            val todayIso = LocalDate.now(zoneId).toString()
            val newHash = queueScheduleSignature(fresh, currentSettings.selectedQueue, todayIso)
            val prevHash = currentSettings.lastNotifiedScheduleHash.ifBlank {
                previousSnapshot?.let { queueScheduleSignature(it, currentSettings.selectedQueue, todayIso) }.orEmpty()
            }

            val scheduleChanged = prevHash.isNotEmpty() && newHash.isNotEmpty() && newHash != prevHash
            val emergency = fresh.emergency
            val newEmergency = emergency != null &&
                emergency.isActive &&
                emergency.messageId != currentSettings.lastNotifiedEmergencyId

            storage.saveSnapshot(fresh)
            if (newHash.isNotEmpty()) {
                storage.markScheduleNotified(newHash)
            }
            if (newEmergency && emergency != null) {
                storage.markEmergencyNotified(emergency.messageId)
            }

            RefreshOutcome(
                snapshot = fresh,
                scheduleChangedForActiveQueue = scheduleChanged,
                newActiveEmergency = newEmergency,
            )
        }
    }

    suspend fun selectQueue(queue: QueueId) {
        storage.setSelectedQueue(queue)
        val snap = storage.cachedSnapshot.first() ?: return
        val todayIso = LocalDate.now(zoneId).toString()
        storage.markScheduleNotified(queueScheduleSignature(snap, queue, todayIso))
    }

    suspend fun addPreset(name: String, queue: QueueId) {
        val cur = storage.settings.first().presets
        val id = "${System.currentTimeMillis()}_${queue.name}"
        storage.savePresets(cur + SavedPreset(id = id, name = name.trim(), queue = queue))
    }

    suspend fun deletePreset(id: String) {
        val cur = storage.settings.first().presets
        storage.savePresets(cur.filterNot { it.id == id })
    }

    suspend fun setIslandLeadMinutes(minutes: Int) = storage.setIslandLeadMinutes(minutes)
    suspend fun setNotifyOnScheduleChange(enabled: Boolean) = storage.setNotifyOnScheduleChange(enabled)
    suspend fun setNotifyOnEmergency(enabled: Boolean) = storage.setNotifyOnEmergency(enabled)

    fun computeStatus(
        snapshot: ScheduleSnapshot?,
        queue: QueueId,
        nowMillis: Long = System.currentTimeMillis(),
    ): CurrentPowerStatus {
        if (snapshot == null) {
            return CurrentPowerStatus(PowerState.UNKNOWN, null, null)
        }

        val zonedNow = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val today = zonedNow.toLocalDate()
        val tomorrow = today.plusDays(1)
        val nowMinute = zonedNow.hour * 60 + zonedNow.minute

        val todaySchedule = snapshot.days.find { it.dateIso == today.toString() }
        val tomorrowSchedule = snapshot.days.find { it.dateIso == tomorrow.toString() }

        if (todaySchedule == null) {
            return CurrentPowerStatus(PowerState.UNKNOWN, null, null)
        }

        val todaySlots = todaySchedule.slotsFor(queue)
        val activeSlot = todaySlots.find { nowMinute in it.startMinute until it.endMinute }

        if (activeSlot != null) {
            // If outage ends at 24:00 and tomorrow starts with 00:00 outage, chain them.
            val endMillis = if (activeSlot.endMinute == 1440) {
                val continuation = tomorrowSchedule?.slotsFor(queue)?.firstOrNull { it.startMinute == 0 }
                if (continuation != null) {
                    minuteOfDayToMillis(tomorrow, continuation.endMinute)
                } else {
                    minuteOfDayToMillis(today, 1440)
                }
            } else {
                minuteOfDayToMillis(today, activeSlot.endMinute)
            }
            return CurrentPowerStatus(
                state = PowerState.POWER_OFF,
                nextTransition = NextTransition(PowerState.POWER_ON, endMillis),
                currentSlot = activeSlot,
            )
        }

        val nextTodaySlot = todaySlots.firstOrNull { it.startMinute > nowMinute }
        if (nextTodaySlot != null) {
            return CurrentPowerStatus(
                state = PowerState.POWER_ON,
                nextTransition = NextTransition(
                    targetState = PowerState.POWER_OFF,
                    atMillis = minuteOfDayToMillis(today, nextTodaySlot.startMinute),
                ),
                currentSlot = null,
            )
        }

        val nextTomorrowSlot = tomorrowSchedule?.slotsFor(queue)?.firstOrNull()
        if (nextTomorrowSlot != null) {
            return CurrentPowerStatus(
                state = PowerState.POWER_ON,
                nextTransition = NextTransition(
                    targetState = PowerState.POWER_OFF,
                    atMillis = minuteOfDayToMillis(tomorrow, nextTomorrowSlot.startMinute),
                ),
                currentSlot = null,
            )
        }

        return CurrentPowerStatus(PowerState.POWER_ON, null, null)
    }

    fun dayFor(snapshot: ScheduleSnapshot?, date: LocalDate): DaySchedule? =
        snapshot?.days?.find { it.dateIso == date.toString() }

    private fun minuteOfDayToMillis(date: LocalDate, minute: Int): Long {
        val base = date.atStartOfDay(zoneId)
        val target = if (minute == 1440) base.plusDays(1) else base.plusMinutes(minute.toLong())
        return target.toInstant().toEpochMilli()
    }

    private fun queueScheduleSignature(
        snapshot: ScheduleSnapshot,
        queue: QueueId,
        fromDateIso: String,
    ): String {
        return snapshot.days
            .filter { it.dateIso >= fromDateIso }
            .joinToString("|") { day ->
                val slots = day.slotsFor(queue).joinToString(",") { "${it.startMinute}-${it.endMinute}" }
                "${day.dateIso}:$slots"
            }
    }
}
