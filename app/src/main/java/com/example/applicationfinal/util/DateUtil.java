package com.example.applicationfinal.util;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** 日期工具（minSdk 24，不使用 java.time）。週從星期一開始。 */
public final class DateUtil {
    private DateUtil() {}

    public static final long DAY = 24L * 60 * 60 * 1000;
    public static final long HOUR = 60L * 60 * 1000;

    public static long dayStart(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** 加 n 天（考慮日光節約，以日曆計算）。 */
    public static long addDays(long ms, int n) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.add(Calendar.DAY_OF_MONTH, n);
        return c.getTimeInMillis();
    }

    /** 該日所在週的星期一 00:00。 */
    public static long weekStart(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(dayStart(ms));
        int dow = c.get(Calendar.DAY_OF_WEEK); // 週日=1 … 週六=7
        int back = (dow + 5) % 7;              // 週一=0 … 週日=6
        c.add(Calendar.DAY_OF_MONTH, -back);
        return c.getTimeInMillis();
    }

    /** 星期一=0 … 星期日=6 */
    public static int dayIndexInWeek(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;
    }

    /** 半夜起來歸屬的「夜晚」：中午 12 點前算前一晚，回傳該晚的日期 00:00。 */
    public static long nightKey(long ms) {
        return dayStart(ms - 12 * HOUR);
    }

    public static int minutesOfDay(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    /** 判斷某分鐘數是否落在夜間時段（可跨午夜）。 */
    public static boolean inRange(int minute, int start, int end) {
        if (start == end) return false;
        if (start < end) return minute >= start && minute < end;
        return minute >= start || minute < end;
    }

    public static String iso(long ms) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(ms));
    }

    public static long parseIso(String s) {
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(s);
            return d == null ? 0 : d.getTime();
        } catch (ParseException e) {
            return 0;
        }
    }

    public static String hm(long ms) {
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(ms));
    }

    public static String md(long ms) {
        return new SimpleDateFormat("M/d", Locale.US).format(new Date(ms));
    }

    public static String ymd(long ms) {
        return new SimpleDateFormat("yyyy/M/d", Locale.US).format(new Date(ms));
    }

    public static String hm(int minuteOfDay) {
        return String.format(Locale.US, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60);
    }
}
