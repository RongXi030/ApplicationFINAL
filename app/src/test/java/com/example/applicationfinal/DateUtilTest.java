package com.example.applicationfinal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.applicationfinal.util.DateUtil;

import org.junit.Test;

import java.util.Calendar;

public class DateUtilTest {

    private static long at(int y, int m, int d, int h, int min) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m - 1, d, h, min);
        return c.getTimeInMillis();
    }

    @Test
    public void weekStartsOnMonday() {
        // 2026-12-19 是星期六
        assertEquals(at(2026, 12, 14, 0, 0), DateUtil.weekStart(at(2026, 12, 19, 15, 30)));
        // 星期日屬於同一週
        assertEquals(at(2026, 12, 14, 0, 0), DateUtil.weekStart(at(2026, 12, 20, 23, 59)));
        // 星期一 00:00 是新的一週
        assertEquals(at(2026, 12, 21, 0, 0), DateUtil.weekStart(at(2026, 12, 21, 0, 0)));
        assertEquals(0, DateUtil.dayIndexInWeek(at(2026, 12, 21, 9, 0)));
        assertEquals(6, DateUtil.dayIndexInWeek(at(2026, 12, 20, 9, 0)));
    }

    @Test
    public void nightKeyGroupsAfterMidnightWithPreviousEvening() {
        long evening = at(2026, 12, 18, 23, 0);
        long earlyMorning = at(2026, 12, 19, 3, 0);
        assertEquals(at(2026, 12, 18, 0, 0), DateUtil.nightKey(evening));
        assertEquals(at(2026, 12, 18, 0, 0), DateUtil.nightKey(earlyMorning));
        assertEquals(at(2026, 12, 19, 0, 0), DateUtil.nightKey(at(2026, 12, 19, 13, 0)));
    }

    @Test
    public void nightRangeCrossesMidnight() {
        int s = 22 * 60, e = 6 * 60;
        assertTrue(DateUtil.inRange(23 * 60, s, e));
        assertTrue(DateUtil.inRange(2 * 60, s, e));
        assertFalse(DateUtil.inRange(6 * 60, s, e));
        assertFalse(DateUtil.inRange(12 * 60, s, e));
        assertTrue(DateUtil.inRange(13 * 60, 12 * 60, 14 * 60));
    }

    @Test
    public void isoRoundTrip() {
        long d = at(2026, 12, 26, 0, 0);
        assertEquals("2026-12-26", DateUtil.iso(d));
        assertEquals(d, DateUtil.parseIso("2026-12-26"));
    }
}
