package com.example.applicationfinal.logic

import android.content.Context
import com.example.applicationfinal.data.CareTypes
import com.example.applicationfinal.data.Db
import com.example.applicationfinal.data.Prefs
import com.example.applicationfinal.util.DateUtil

/** 疲勞提醒判斷（M05）。結果只給照顧者本人看，不寫進群組資料。 */
object Fatigue {
    const val NIGHT = "night"
    const val LIMIT = "limit"

    /** 條件一：連續 7 晚，每晚「半夜起來」≥ 2 次（FR-05-1）。今晚還沒結束時，也看到昨晚為止的 7 晚。 */
    fun nightCondition(c: Context): Boolean {
        val db = Db.get(c)
        val tonight = DateUtil.nightKey(System.currentTimeMillis())
        return sevenNights(db, tonight) || sevenNights(db, DateUtil.addDays(tonight, -1))
    }

    private fun sevenNights(db: Db, lastNight: Long): Boolean {
        for (i in 0 until 7) {
            val night = DateUtil.addDays(lastNight, -i)
            // 夜晚 = 當日 12:00 到隔日 12:00
            val from = night + 12 * DateUtil.HOUR
            val to = DateUtil.addDays(night, 1) + 12 * DateUtil.HOUR
            if (db.count(CareTypes.NIGHT, from, to) < 2) return false
        }
        return true
    }

    /** 可以設定單日上限的項目（半夜起來另有條件一）。 */
    @JvmField
    val LIMIT_ITEMS = arrayOf(
        CareTypes.DIAPER, CareTypes.TURN, CareTypes.MED, CareTypes.FEED,
        CareTypes.BATH, CareTypes.CLINIC, CareTypes.OTHER
    )

    /**
     * 條件二：單一項目今天的次數超過照顧者替該項目設定的上限（FR-05-2）。
     * 不把不同項目加總。回傳超過的項目；都沒超過回傳 null。
     */
    fun overLimitItem(c: Context): String? {
        val today = DateUtil.dayStart(System.currentTimeMillis())
        val db = Db.get(c)
        for (t in LIMIT_ITEMS) {
            val lim = Prefs.itemLimit(c, t)
            if (lim > 0 && db.count(t, today, DateUtil.addDays(today, 1)) > lim) return t
        }
        return null
    }

    /** 首頁要顯示的提醒種類；沒有則回傳 null。 */
    fun active(c: Context): String? {
        if (!Prefs.fatigueOn(c)) return null
        val now = System.currentTimeMillis()
        if (now >= Prefs.dismissedUntil(c, NIGHT) && nightCondition(c)) return NIGHT
        if (now >= Prefs.dismissedUntil(c, LIMIT) && overLimitItem(c) != null) return LIMIT
        return null
    }

    fun dismiss(c: Context, kind: String) {
        Prefs.setDismissedUntil(c, kind, System.currentTimeMillis() + 3 * DateUtil.DAY)
    }
}
