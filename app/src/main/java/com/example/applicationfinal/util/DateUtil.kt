package com.example.applicationfinal.util

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 日期工具（minSdk 24，不使用 java.time）。週從星期一開始。 */
object DateUtil {
    const val DAY = 24L * 60 * 60 * 1000
    const val HOUR = 60L * 60 * 1000

    @JvmStatic
    fun dayStart(ms: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = ms
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    /** 加 n 天（考慮日光節約，以日曆計算）。 */
    @JvmStatic
    fun addDays(ms: Long, n: Int): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = ms
        c.add(Calendar.DAY_OF_MONTH, n)
        return c.timeInMillis
    }

    /** 該日所在週的星期一 00:00。 */
    @JvmStatic
    fun weekStart(ms: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = dayStart(ms)
        val dow = c.get(Calendar.DAY_OF_WEEK) // 週日=1 … 週六=7
        val back = (dow + 5) % 7               // 週一=0 … 週日=6
        c.add(Calendar.DAY_OF_MONTH, -back)
        return c.timeInMillis
    }

    /** 星期一=0 … 星期日=6 */
    @JvmStatic
    fun dayIndexInWeek(ms: Long): Int {
        val c = Calendar.getInstance()
        c.timeInMillis = ms
        return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
    }

    /** 半夜起來歸屬的「夜晚」：中午 12 點前算前一晚，回傳該晚的日期 00:00。 */
    @JvmStatic
    fun nightKey(ms: Long): Long = dayStart(ms - 12 * HOUR)

    @JvmStatic
    fun minutesOfDay(ms: Long): Int {
        val c = Calendar.getInstance()
        c.timeInMillis = ms
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    /** 判斷某分鐘數是否落在夜間時段（可跨午夜）。 */
    @JvmStatic
    fun inRange(minute: Int, start: Int, end: Int): Boolean {
        if (start == end) return false
        if (start < end) return minute >= start && minute < end
        return minute >= start || minute < end
    }

    @JvmStatic
    fun iso(ms: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))

    @JvmStatic
    fun parseIso(s: String?): Long {
        return try {
            val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(s!!)
            d?.time ?: 0
        } catch (e: ParseException) {
            0
        }
    }

    @JvmStatic
    fun hm(ms: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(ms))

    @JvmStatic
    fun md(ms: Long): String = SimpleDateFormat("M/d", Locale.US).format(Date(ms))

    @JvmStatic
    fun ymd(ms: Long): String = SimpleDateFormat("yyyy/M/d", Locale.US).format(Date(ms))

    @JvmStatic
    fun hm(minuteOfDay: Int): String = String.format(Locale.US, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)
}
