package com.example.applicationfinal.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.applicationfinal.R
import com.example.applicationfinal.data.Db
import com.example.applicationfinal.data.Models
import com.example.applicationfinal.data.Prefs
import com.example.applicationfinal.logic.SlotUtil
import com.example.applicationfinal.sync.Sync
import com.example.applicationfinal.util.DateUtil

/** 排程：每週一週報推播、認領時段的前一天提醒（FR-02-5、FR-04-3）。 */
object Alarms {
    const val ACTION_WEEKLY = "com.example.applicationfinal.WEEKLY"
    const val ACTION_DAY_BEFORE = "com.example.applicationfinal.DAY_BEFORE"

    private fun pi(c: Context, action: String, slotId: Long): PendingIntent {
        val i = Intent(c, ReminderReceiver::class.java).setAction(action).putExtra("slot", slotId)
        val req = if (ACTION_WEEKLY == action) 1 else (1000 + slotId).toInt()
        return PendingIntent.getBroadcast(c, req, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** 下一個星期一 08:00。 */
    fun scheduleWeekly(c: Context) {
        val now = System.currentTimeMillis()
        var t = DateUtil.weekStart(now) + 8 * DateUtil.HOUR
        if (t <= now) t = DateUtil.addDays(DateUtil.weekStart(now), 7) + 8 * DateUtil.HOUR
        val am = c.getSystemService(AlarmManager::class.java)
        am.set(AlarmManager.RTC_WAKEUP, t, pi(c, ACTION_WEEKLY, 0))
    }

    /** 認領時段前一天 20:00 提醒認領者。 */
    fun scheduleDayBefore(c: Context, s: Models.Slot) {
        val t = DateUtil.parseIso(s.date) - 4 * DateUtil.HOUR // 前一天 20:00
        if (t <= System.currentTimeMillis()) return
        c.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC_WAKEUP, t, pi(c, ACTION_DAY_BEFORE, s.id))
    }

    fun cancelDayBefore(c: Context, slotId: Long) {
        c.getSystemService(AlarmManager::class.java).cancel(pi(c, ACTION_DAY_BEFORE, slotId))
    }

    /** App 啟動或開機時重新排程。 */
    fun rescheduleAll(c: Context) {
        scheduleWeekly(c)
        val cloud = Sync.get(c).connected()
        val me = Prefs.currentUserId(c)
        for (s in Db.get(c).slotsFrom(DateUtil.iso(System.currentTimeMillis()))) {
            if (s.isClaimed() && (!cloud || s.claimerId == me)) scheduleDayBefore(c, s)
        }
    }

    /** 若本週一已過而尚未推播週報，就補推（手機關機或排程延遲時）。 */
    fun catchUpWeekly(c: Context) {
        val db = Db.get(c)
        if (db.group() == null) return
        val thisWeek = DateUtil.weekStart(System.currentTimeMillis())
        if (System.currentTimeMillis() < thisWeek + 8 * DateUtil.HOUR) return
        if (Prefs.lastWeeklyPush(c) >= thisWeek) return
        Prefs.setLastWeeklyPush(c, thisWeek)
        if (db.count(DateUtil.addDays(thisWeek, -7), thisWeek) == 0) return // 上週沒有紀錄就不推
        // 每支手機只通知自己的使用者，避免多支手機重複送
        Notifier.local(c, Prefs.currentUserId(c), Prefs.N_WEEKLY) { lc -> lc.getString(R.string.notif_weekly) }
    }

    internal fun fireDayBefore(c: Context, slotId: Long) {
        val s = Db.get(c).slot(slotId)
        if (s == null || !s.isClaimed()) return
        // 雲端模式：只由認領者自己的手機提醒
        if (Sync.get(c).connected() && s.claimerId != Prefs.currentUserId(c)) return
        Notifier.local(c, s.claimerId, Prefs.N_SCHEDULE) { lc ->
            val msg = lc.getString(R.string.notif_day_before, SlotUtil.title(lc, s))
            if (s.withNotes) msg + lc.getString(R.string.notif_day_before_notes) else msg
        }
    }
}
