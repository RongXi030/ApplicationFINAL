package com.example.applicationfinal

import com.example.applicationfinal.util.DateUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class DateUtilTest {

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int): Long {
        val c = Calendar.getInstance()
        c.clear()
        c.set(y, m - 1, d, h, min)
        return c.timeInMillis
    }

    @Test
    fun weekStartsOnMonday() {
        // 2026-12-19 是星期六
        assertEquals(at(2026, 12, 14, 0, 0), DateUtil.weekStart(at(2026, 12, 19, 15, 30)))
        // 星期日屬於同一週
        assertEquals(at(2026, 12, 14, 0, 0), DateUtil.weekStart(at(2026, 12, 20, 23, 59)))
        // 星期一 00:00 是新的一週
        assertEquals(at(2026, 12, 21, 0, 0), DateUtil.weekStart(at(2026, 12, 21, 0, 0)))
        assertEquals(0, DateUtil.dayIndexInWeek(at(2026, 12, 21, 9, 0)))
        assertEquals(6, DateUtil.dayIndexInWeek(at(2026, 12, 20, 9, 0)))
    }

    @Test
    fun nightKeyGroupsAfterMidnightWithPreviousEvening() {
        val evening = at(2026, 12, 18, 23, 0)
        val earlyMorning = at(2026, 12, 19, 3, 0)
        assertEquals(at(2026, 12, 18, 0, 0), DateUtil.nightKey(evening))
        assertEquals(at(2026, 12, 18, 0, 0), DateUtil.nightKey(earlyMorning))
        assertEquals(at(2026, 12, 19, 0, 0), DateUtil.nightKey(at(2026, 12, 19, 13, 0)))
    }

    @Test
    fun nightRangeCrossesMidnight() {
        val s = 22 * 60
        val e = 6 * 60
        assertTrue(DateUtil.inRange(23 * 60, s, e))
        assertTrue(DateUtil.inRange(2 * 60, s, e))
        assertFalse(DateUtil.inRange(6 * 60, s, e))
        assertFalse(DateUtil.inRange(12 * 60, s, e))
        assertTrue(DateUtil.inRange(13 * 60, 12 * 60, 14 * 60))
    }

    @Test
    fun isoRoundTrip() {
        val d = at(2026, 12, 26, 0, 0)
        assertEquals("2026-12-26", DateUtil.iso(d))
        assertEquals(d, DateUtil.parseIso("2026-12-26"))
    }
}
