package com.example.applicationfinal.logic

import android.content.Context
import com.example.applicationfinal.R
import com.example.applicationfinal.data.Db
import com.example.applicationfinal.data.Models
import com.example.applicationfinal.util.DateUtil

/** 班表時段的共用邏輯（M04）。 */
object SlotUtil {
    const val MORNING = 0
    const val AFTERNOON = 1
    const val EVENING = 2
    const val FULL = 3

    const val STATUS_PENDING = 0
    const val STATUS_CLAIMED = 1
    const val STATUS_DONE = 2

    fun period(c: Context, p: Int): String = when (p) {
        MORNING -> c.getString(R.string.period_morning)
        AFTERNOON -> c.getString(R.string.period_afternoon)
        EVENING -> c.getString(R.string.period_evening)
        else -> c.getString(R.string.period_full)
    }

    fun startHour(p: Int): Int = if (p == AFTERNOON) 13 else if (p == EVENING) 18 else 8

    fun endHour(p: Int): Int = if (p == MORNING) 12 else if (p == AFTERNOON) 18 else if (p == EVENING) 22 else 20

    fun start(s: Models.Slot): Long = DateUtil.parseIso(s.date) + startHour(s.period) * DateUtil.HOUR

    fun end(s: Models.Slot): Long = DateUtil.parseIso(s.date) + endHour(s.period) * DateUtil.HOUR

    fun status(s: Models.Slot): Int {
        if (System.currentTimeMillis() >= end(s)) return if (s.isClaimed()) STATUS_DONE else STATUS_PENDING
        return if (s.isClaimed()) STATUS_CLAIMED else STATUS_PENDING
    }

    fun isPast(s: Models.Slot): Boolean = System.currentTimeMillis() >= end(s)

    /** 「週六 12/26 全天」 */
    fun title(c: Context, s: Models.Slot): String {
        val d = DateUtil.parseIso(s.date)
        val wk = c.resources.getStringArray(R.array.weekdays)
        return wk[DateUtil.dayIndexInWeek(d)] + " " + DateUtil.md(d) + " " + period(c, s.period)
    }

    fun statusText(c: Context, db: Db, s: Models.Slot): String = when (status(s)) {
        STATUS_DONE -> c.getString(R.string.slot_done, db.nickname(s.claimerId))
        STATUS_CLAIMED -> c.getString(R.string.slot_claimed, db.nickname(s.claimerId))
        else -> if (isPast(s)) c.getString(R.string.slot_expired) else c.getString(R.string.slot_pending)
    }

    /** 3 天內仍無人認領，且尚未再提醒過（FR-04-4，每時段限 1 次）。 */
    fun canRemind(s: Models.Slot): Boolean {
        val now = System.currentTimeMillis()
        val st = start(s)
        return !s.isClaimed() && !s.reminded && st > now && st - now <= 3 * DateUtil.DAY
    }

    /** 認領者可在 24 小時前取消（FR-04-6）。 */
    fun canCancel(s: Models.Slot): Boolean =
        s.isClaimed() && start(s) - System.currentTimeMillis() >= 24 * DateUtil.HOUR
}
