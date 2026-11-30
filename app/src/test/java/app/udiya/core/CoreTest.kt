package app.udiya.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class CoreTest {
    private val seoul = ZoneId.of("Asia/Seoul")

    @Test fun dayWindow() {
        val w = TimeWindow(7 * 60, 22 * 60)
        assertTrue(w.contains(LocalTime.of(7, 0)))
        assertTrue(w.contains(LocalTime.of(21, 59)))
        assertFalse(w.contains(LocalTime.of(22, 0)))
        assertFalse(w.contains(LocalTime.of(6, 59)))
    }

    @Test fun overnightWindow() {
        val w = TimeWindow(22 * 60, 6 * 60)
        assertTrue(w.contains(LocalTime.of(23, 30)))
        assertTrue(w.contains(LocalTime.of(2, 0)))
        assertFalse(w.contains(LocalTime.of(12, 0)))
    }

    @Test fun sameStartEndIsInvalid() {
        val w = TimeWindow(480, 480)
        assertFalse(w.valid)
        assertFalse(w.contains(LocalTime.of(8, 0)))
        assertNull(w.nextBoundary(LocalDateTime.now()))
    }

    @Test fun nextBoundary() {
        val w = TimeWindow(7 * 60, 22 * 60)
        val d = LocalDateTime.of(2026, 11, 29, 6, 0)
        assertEquals(d.withHour(7), w.nextBoundary(d))
        assertEquals(d.withHour(22), w.nextBoundary(d.withHour(7)))
        assertEquals(d.plusDays(1).withHour(7), w.nextBoundary(d.withHour(22)))
    }

    @Test fun rowRoundTrip() {
        val ts = LocalDateTime.of(2026, 11, 29, 7, 5, 12).atZone(seoul).toInstant().toEpochMilli()
        val f = Fix(ts, 37.5665123, 126.9780456, 12.4f)
        val row = SheetRows.toRow(f, seoul)
        assertEquals(listOf<Any>("2026-11-29", "07:05:12", 37.566512, 126.978046, 12), row)
        val back = SheetRows.parse(row, seoul)!!
        assertEquals(ts, back.ts)
        assertEquals(37.566512, back.lat, 1e-9)
    }

    @Test fun headerIsSkipped() {
        assertNull(SheetRows.parse(SheetRows.HEADER, seoul))
    }

    @Test fun sheetIdFromLink() {
        val id = "1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789_-xy"
        assertEquals(id, SheetRows.sheetIdFrom("https://docs.google.com/spreadsheets/d/$id/edit?usp=sharing"))
        assertEquals(id, SheetRows.sheetIdFrom("  $id "))
        assertNull(SheetRows.sheetIdFrom("hello"))
    }

    @Test fun kidNameInTitle() {
        assertEquals("어디야 위치기록 (지우)", SheetRows.titleFor("어디야 위치기록", " 지우 "))
        assertEquals("어디야 위치기록", SheetRows.titleFor("어디야 위치기록", ""))
        assertEquals("지우", SheetRows.kidNameFromTitle("어디야 위치기록 (지우)"))
        assertNull(SheetRows.kidNameFromTitle("어디야 위치기록"))
    }
}
