package com.lumen.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class QueueId(val label: String) {
    Q1_1("1.1"), Q1_2("1.2"),
    Q2_1("2.1"), Q2_2("2.2"),
    Q3_1("3.1"), Q3_2("3.2"),
    Q4_1("4.1"), Q4_2("4.2"),
    Q5_1("5.1"), Q5_2("5.2"),
    Q6_1("6.1"), Q6_2("6.2");

    companion object {
        fun fromLabel(raw: String): QueueId? = entries.find { it.label == raw.trim() }
    }
}

@Serializable
data class OutageSlot(
    val startMinute: Int, // 0..1439
    val endMinute: Int,   // 1..1440
) {
    init {
        require(startMinute in 0..1439 && endMinute in 1..1440 && startMinute < endMinute) {
            "Invalid slot: $startMinute..$endMinute"
        }
    }

    val durationMinutes: Int get() = endMinute - startMinute

    fun format(): String = "${formatMinute(startMinute)} – ${formatMinute(endMinute)}"

    companion object {
        fun formatMinute(totalMinutes: Int): String {
            val h = totalMinutes / 60
            val m = totalMinutes % 60
            return "%02d:%02d".format(h, m)
        }
    }
}

@Serializable
data class DaySchedule(
    val dateIso: String, // YYYY-MM-DD
    val slotsByQueue: Map<QueueId, List<OutageSlot>>,
    val sourceMessageId: Long,
    val publishedAtMillis: Long,
    val rawText: String,
) {
    fun slotsFor(queue: QueueId): List<OutageSlot> = slotsByQueue[queue].orEmpty()
}

@Serializable
data class EmergencyAlert(
    val messageId: Long,
    val text: String,
    val publishedAtMillis: Long,
    val isActive: Boolean,
)

@Serializable
data class ScheduleSnapshot(
    val regionId: String,
    val days: List<DaySchedule>,
    val emergency: EmergencyAlert? = null,
    val updatedAtMillis: Long,
)

@Serializable
data class SavedPreset(
    val id: String,
    val name: String,
    val queue: QueueId,
)

enum class PowerState {
    POWER_ON,
    POWER_OFF,
    UNKNOWN,
}

data class NextTransition(
    val targetState: PowerState,
    val atMillis: Long,
)

data class CurrentPowerStatus(
    val state: PowerState,
    val nextTransition: NextTransition?,
    val currentSlot: OutageSlot?,
)
