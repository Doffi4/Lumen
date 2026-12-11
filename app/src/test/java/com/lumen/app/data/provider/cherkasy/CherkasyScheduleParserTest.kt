package com.lumen.app.data.provider.cherkasy

import com.lumen.app.domain.model.OutageSlot
import com.lumen.app.domain.model.QueueId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class CherkasyScheduleParserTest {

    private fun kyivMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, CherkasyScheduleParser.KYIV_ZONE)
            .toInstant()
            .toEpochMilli()

    @Test
    fun parsesFullDayScheduleIncluding2400AndHalfHours() {
        val post = RawTelegramPost(
            messageId = 100,
            publishedAtMillis = kyivMillis(2026, 12, 9, 10, 0),
            text = """
                Оновлення графіка погодинних відключень (ГПВ) на 9 грудня

                Години відсутності електропостачання для всіх споживачів Черкаської області:

                1.1 14:00 - 18:00, 20:00 - 23:00
                1.2 15:00 - 18:00, 21:00 - 24:00
                5.1 12:30 - 16:00, 18:00 - 21:00
            """.trimIndent(),
        )

        val snap = CherkasyScheduleParser.parse(listOf(post), kyivMillis(2026, 12, 9, 10, 5))
        assertEquals(1, snap.days.size)
        val day = snap.days.first()
        assertEquals("2026-12-09", day.dateIso)
        assertEquals(
            listOf(OutageSlot(840, 1080), OutageSlot(1200, 1380)),
            day.slotsFor(QueueId.Q1_1),
        )
        assertEquals(
            listOf(OutageSlot(900, 1080), OutageSlot(1260, 1440)),
            day.slotsFor(QueueId.Q1_2),
        )
        assertEquals(
            listOf(OutageSlot(750, 960), OutageSlot(1080, 1260)),
            day.slotsFor(QueueId.Q5_1),
        )
    }

    @Test
    fun ignoresIndustrialGopPostAndMergesEveningUpdate() {
        val gopPost = RawTelegramPost(
            messageId = 200,
            publishedAtMillis = kyivMillis(2026, 12, 9, 18, 0),
            text = """Відповідно до команди НЕК "Укренерго" для промисловості та бізнесу Черкаської області 10 грудня з 00:00 до 24:00 будуть застосовані графіки обмеження потужності (ГОП).""",
        )
        val basePost = RawTelegramPost(
            messageId = 201,
            publishedAtMillis = kyivMillis(2026, 12, 9, 19, 0),
            text = """
                10 грудня з 00:00 до 24:00 у Черкаській області будуть застосовані графіки погодинних відключень (ГПВ).
                1.1 03:00 - 05:00, 08:00 - 11:00, 14:00 - 17:00, 20:00 - 22:00
                5.1 01:00 - 03:00, 08:00 - 10:00, 18:00 - 21:00
            """.trimIndent(),
        )
        val eveningUpdate = RawTelegramPost(
            messageId = 205,
            publishedAtMillis = kyivMillis(2026, 12, 10, 17, 30),
            text = """
                Оновлення графіка погодинних відключень (ГПВ) на 10 грудня
                1.1 20:00 - 24:00
            """.trimIndent(),
        )

        val snap = CherkasyScheduleParser.parse(
            listOf(gopPost, basePost, eveningUpdate),
            kyivMillis(2026, 12, 10, 17, 35),
        )
        assertEquals(1, snap.days.size)
        val day = snap.days.first()
        assertEquals("2026-12-10", day.dateIso)

        // Queue 1.1 keeps past slots before 17:30 + new evening slot 20:00-24:00
        assertEquals(
            listOf(
                OutageSlot(180, 300),
                OutageSlot(480, 660),
                OutageSlot(840, 1020),
                OutageSlot(1200, 1440),
            ),
            day.slotsFor(QueueId.Q1_1),
        )
        // Queue 5.1 omitted in evening update -> past slots preserved, 18:00-21:00 dropped
        assertEquals(
            listOf(OutageSlot(60, 180), OutageSlot(480, 600)),
            day.slotsFor(QueueId.Q5_1),
        )
        assertNull(snap.emergency)
    }

    @Test
    fun detectsEmergencyOutagesAndCancellation() {
        val gavStart = RawTelegramPost(
            messageId = 301,
            publishedAtMillis = kyivMillis(2026, 12, 11, 7, 0),
            text = "У Черкаській області застосовані графіки аварійних відключень (ГАВ).",
        )
        val snapActive = CherkasyScheduleParser.parse(
            listOf(gavStart),
            kyivMillis(2026, 12, 11, 7, 10),
        )
        assertNotNull(snapActive.emergency)
        assertTrue(snapActive.emergency!!.isActive)

        val gavCancel = RawTelegramPost(
            messageId = 302,
            publishedAtMillis = kyivMillis(2026, 12, 11, 8, 0),
            text = "Графіки аварійних відключень (ГАВ) у Черкаській області скасовано.",
        )
        val snapCancelled = CherkasyScheduleParser.parse(
            listOf(gavStart, gavCancel),
            kyivMillis(2026, 12, 11, 8, 5),
        )
        assertNotNull(snapCancelled.emergency)
        assertFalse(snapCancelled.emergency!!.isActive)
    }
}
