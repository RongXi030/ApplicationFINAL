package com.example.applicationfinal.logic

import android.content.Context
import com.example.applicationfinal.R
import com.example.applicationfinal.data.CareTypes
import com.example.applicationfinal.data.Db
import com.example.applicationfinal.util.DateUtil
import java.util.Calendar

/**
 * 週報統計（M02）。由照顧紀錄即時統計，不另存資料。
 * 只統計「照顧量」，不依記錄者分組，因此不會比較家人之間誰做得多（FR-02-4）。
 */
class WeekStats(c: Context, @JvmField val weekStart: Long) {
    /** [項目][星期一..日] */
    @JvmField
    val daily = Array(CareTypes.MAIN.size) { IntArray(7) }

    @JvmField
    val totals = IntArray(CareTypes.MAIN.size)

    @JvmField
    val prevTotals = IntArray(CareTypes.MAIN.size)

    /** 每晚半夜起來次數（以夜晚歸屬，週一晚…週日晚）。 */
    @JvmField
    val nights = IntArray(7)

    @JvmField
    var total = 0

    @JvmField
    var prevTotal = 0

    init {
        val db = Db.get(c)
        val ni = index(CareTypes.NIGHT)
        val end = DateUtil.addDays(weekStart, 7)
        for (r in db.records(weekStart, end)) {
            val t = index(r.type)
            if (t < 0 || t == ni) continue // 半夜起來另外依「夜晚」歸屬
            daily[t][DateUtil.dayIndexInWeek(r.ts)]++
            totals[t]++
            total++
        }
        // 半夜起來：週一 12:00 到下週一 12:00，凌晨的紀錄算前一晚
        for (r in db.records(weekStart + 12 * DateUtil.HOUR, end + 12 * DateUtil.HOUR)) {
            if (CareTypes.NIGHT != r.type) continue
            val i = nightIndex(weekStart, r.ts)
            if (i < 0 || i >= 7) continue
            nights[i]++
            daily[ni][i]++
            totals[ni]++
            total++
        }
        val prevStart = DateUtil.addDays(weekStart, -7)
        for (r in db.records(prevStart, weekStart + 12 * DateUtil.HOUR)) {
            val t = index(r.type)
            if (t < 0) continue
            if (t == ni) {
                val i = nightIndex(prevStart, r.ts)
                if (i < 0 || i >= 7) continue
            } else if (r.ts >= weekStart) {
                continue
            }
            prevTotals[t]++
            prevTotal++
        }
    }

    companion object {
        private fun nightIndex(weekStart: Long, ts: Long): Int =
            Math.round((DateUtil.nightKey(ts) - weekStart) / DateUtil.DAY.toDouble()).toInt()

        @JvmStatic
        fun index(type: String?): Int {
            for (i in CareTypes.MAIN.indices) if (CareTypes.MAIN[i] == type) return i
            return -1
        }

        /** 朗讀用的日期：「12 月 7 日」。寫成「12/7」時語音會念成分數。 */
        internal fun spokenDate(c: Context, ms: Long): String {
            val cal = Calendar.getInstance()
            cal.timeInMillis = ms
            return c.getString(R.string.speak_date, cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
        }
    }

    fun nightTotal(): Int = totals[index(CareTypes.NIGHT)]

    /** 給語音朗讀與 LINE 分享的文字摘要。 */
    fun summary(c: Context, elder: String?): String {
        val sb = StringBuilder()
        sb.append(
            c.getString(
                R.string.week_speak_intro, spokenDate(c, weekStart),
                spokenDate(c, DateUtil.addDays(weekStart, 6)), elder, total
            )
        )
        for (i in CareTypes.MAIN.indices) {
            if (totals[i] == 0) continue
            sb.append(c.getString(R.string.week_speak_item, CareTypes.label(c, CareTypes.MAIN[i]), totals[i]))
        }
        var nightNights = 0
        for (n in nights) if (n > 0) nightNights++
        sb.append(c.getString(R.string.week_speak_night, nightNights, nightTotal()))
        val diff = total - prevTotal
        if (diff > 0) sb.append(c.getString(R.string.week_speak_more, diff))
        else if (diff < 0) sb.append(c.getString(R.string.week_speak_less, -diff))
        else sb.append(c.getString(R.string.week_speak_same))
        return sb.toString()
    }
}
