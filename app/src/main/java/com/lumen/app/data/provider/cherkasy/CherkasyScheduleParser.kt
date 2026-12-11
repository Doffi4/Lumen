package com.lumen.app.data.provider.cherkasy

import com.lumen.app.domain.model.DaySchedule
import com.lumen.app.domain.model.EmergencyAlert
import com.lumen.app.domain.model.OutageSlot
import com.lumen.app.domain.model.QueueId
import com.lumen.app.domain.model.ScheduleSnapshot
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class RawTelegramPost(
    val messageId: Long,
    val publishedAtMillis: Long,
    val text: String,
)

object CherkasyScheduleParser {

    val KYIV_ZONE: ZoneId = ZoneId.of("Europe/Kyiv")
    const val REGION_ID = "cherkasy"

    private val UK_MONTHS = mapOf(
        "січня" to 1,
        "лютого" to 2,
        "березня" to 3,
        "квітня" to 4,
        "травня" to 5,
        "червня" to 6,
        "липня" to 7,
        "серпня" to 8,
        "вересня" to 9,
        "жовтня" to 10,
        "листопада" to 11,
        "грудня" to 12,
    )

    private val DATE_REGEX = Regex(
        """(?i)\b(\d{1,2})\s+(січня|лютого|березня|квітня|травня|червня|липня|серпня|вересня|жовтня|листопада|грудня)\b"""
    )
    private val QUEUE_LINE_REGEX = Regex("""^\s*([1-6]\.[1-2])[\s:–—-]+(.+)$""")
    private val SLOT_REGEX = Regex("""(\d{1,2}):(\d{2})\s*[-–—]\s*(\d{1,2}):(\d{2})""")
    private val EMERGENCY_REGEX = Regex("""(?i)(графік\w*\s+аварійн\w*\s+відключень|\bГАВ\b|\bСГАВ\b|аварійн\w*\s+відключен\w*)""")
    private val EMERGENCY_CANCEL_REGEX = Regex("""(?i)(скасован|відмінен|знят[оі]|припинен)""")
    private val GOP_ONLY_REGEX = Regex("""(?i)(графік\w*\s+обмеження\s+потужності|\bГОП\b)""")

    fun parse(posts: List<RawTelegramPost>, nowMillis: Long): ScheduleSnapshot {
        val sorted = posts.sortedBy { it.messageId }
        val daysByDate = linkedMapOf<LocalDate, DaySchedule>()
        var latestEmergency: EmergencyAlert? = null

        for (post in sorted) {
            val text = post.text.trim()
            if (text.isEmpty()) continue

            // Detect emergency outages (ГАВ / СГАВ) independently from hourly schedules.
            if (EMERGENCY_REGEX.containsMatchIn(text)) {
                val isCancelled = EMERGENCY_CANCEL_REGEX.containsMatchIn(text)
                latestEmergency = EmergencyAlert(
                    messageId = post.messageId,
                    text = text,
                    publishedAtMillis = post.publishedAtMillis,
                    isActive = !isCancelled,
                )
            }

            val parsedQueues = parseQueues(text)
            if (parsedQueues.isEmpty()) {
                // Skip industrial-only ГОП and non-schedule news posts.
                if (GOP_ONLY_REGEX.containsMatchIn(text)) continue
                continue
            }

            val targetDate = extractDate(text, post.publishedAtMillis) ?: continue
            val existing = daysByDate[targetDate]
            val mergedQueues = mergeWithExisting(
                existing = existing,
                incoming = parsedQueues,
                targetDate = targetDate,
                publishedAtMillis = post.publishedAtMillis,
            )

            daysByDate[targetDate] = DaySchedule(
                dateIso = targetDate.toString(),
                slotsByQueue = mergedQueues,
                sourceMessageId = post.messageId,
                publishedAtMillis = post.publishedAtMillis,
                rawText = text,
            )
        }

        // Keep emergency alert only if it is recent (last 24 hours).
        val freshEmergency = latestEmergency?.takeIf {
            nowMillis - it.publishedAtMillis <= 24L * 60 * 60 * 1000
        }

        val sortedDays = daysByDate.entries
            .sortedBy { it.key }
            .map { it.value }

        return ScheduleSnapshot(
            regionId = REGION_ID,
            days = sortedDays,
            emergency = freshEmergency,
            updatedAtMillis = nowMillis,
        )
    }

    internal fun extractDate(text: String, publishedAtMillis: Long): LocalDate? {
        val match = DATE_REGEX.find(text) ?: return null
        val day = match.groupValues[1].toIntOrNull() ?: return null
        val month = UK_MONTHS[match.groupValues[2].lowercase()] ?: return null

        val pubDate = Instant.ofEpochMilli(publishedAtMillis).atZone(KYIV_ZONE).toLocalDate()
        val year = when {
            pubDate.monthValue == 12 && month == 1 -> pubDate.year + 1
            pubDate.monthValue == 1 && month == 12 -> pubDate.year - 1
            else -> pubDate.year
        }
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }

    internal fun parseQueues(text: String): Map<QueueId, List<OutageSlot>> {
        val result = linkedMapOf<QueueId, List<OutageSlot>>()
        for (line in text.lineSequence()) {
            val lineMatch = QUEUE_LINE_REGEX.find(line) ?: continue
            val queue = QueueId.fromLabel(lineMatch.groupValues[1]) ?: continue
            val rhs = lineMatch.groupValues[2]

            val slots = SLOT_REGEX.findAll(rhs).mapNotNull { m ->
                val sh = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                val sm = m.groupValues[2].toIntOrNull() ?: return@mapNotNull null
                val eh = m.groupValues[3].toIntOrNull() ?: return@mapNotNull null
                val em = m.groupValues[4].toIntOrNull() ?: return@mapNotNull null
                val startMin = sh * 60 + sm
                val endMin = eh * 60 + em
                if (startMin in 0..1439 && endMin in 1..1440 && startMin < endMin) {
                    OutageSlot(startMin, endMin)
                } else {
                    null
                }
            }.toList()

            if (slots.isNotEmpty()) {
                result[queue] = normalizeSlots(slots)
            }
        }
        return result
    }

    private fun mergeWithExisting(
        existing: DaySchedule?,
        incoming: Map<QueueId, List<OutageSlot>>,
        targetDate: LocalDate,
        publishedAtMillis: Long,
    ): Map<QueueId, List<OutageSlot>> {
        if (existing == null) return incoming

        val pubZoned = Instant.ofEpochMilli(publishedAtMillis).atZone(KYIV_ZONE)
        // If published before the target date, it completely supersedes earlier posts for that date.
        if (pubZoned.toLocalDate().isBefore(targetDate)) {
            return incoming
        }

        // Same-day update: preserve past slots up to publication minute so the 24h timeline stays intact,
        // and replace everything from publication minute onward with the latest post.
        val cutoffMinute = (pubZoned.hour * 60 + pubZoned.minute).coerceIn(0, 1440)
        val merged = linkedMapOf<QueueId, List<OutageSlot>>()

        for (queue in QueueId.entries) {
            val pastSlots = existing.slotsFor(queue).mapNotNull { slot ->
                when {
                    slot.endMinute <= cutoffMinute -> slot
                    slot.startMinute < cutoffMinute -> OutageSlot(slot.startMinute, cutoffMinute)
                    else -> null
                }
            }
            val newSlots = incoming[queue].orEmpty()
            val combined = normalizeSlots(pastSlots + newSlots)
            if (combined.isNotEmpty()) {
                merged[queue] = combined
            }
        }
        return merged
    }

    private fun normalizeSlots(slots: List<OutageSlot>): List<OutageSlot> {
        if (slots.isEmpty()) return emptyList()
        val sorted = slots.sortedBy { it.startMinute }
        val merged = mutableListOf(sorted.first())
        for (i in 1 until sorted.size) {
            val prev = merged.last()
            val cur = sorted[i]
            if (cur.startMinute <= prev.endMinute) {
                merged[merged.lastIndex] = OutageSlot(
                    startMinute = prev.startMinute,
                    endMinute = maxOf(prev.endMinute, cur.endMinute),
                )
            } else {
                merged.add(cur)
            }
        }
        return merged
    }
}
