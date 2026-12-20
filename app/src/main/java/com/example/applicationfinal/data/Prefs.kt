package com.example.applicationfinal.data

import android.content.Context
import android.content.SharedPreferences

/**
 * 設定值。
 * - 「app」：目前使用者、每位使用者自己的語言／字級／通知設定（FR-07-3）。
 * - 「private_local」：照顧者的私人區設定，只存本機、不進群組資料（NFR-09、規格書第 9 節）。
 */
object Prefs {
    private fun app(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("app", Context.MODE_PRIVATE)

    private fun priv(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("private_local", Context.MODE_PRIVATE)

    // ── 目前使用者 ──
    fun currentUserId(c: Context): Long = app(c).getLong("current_user", 0)

    fun setCurrentUser(c: Context, id: Long) = app(c).edit().putLong("current_user", id).apply()

    // ── 雲端群組 ID（空字串＝尚未連上雲端） ──
    fun cloudGid(c: Context): String = app(c).getString("cloud_gid", "")!!

    fun setCloudGid(c: Context, gid: String) = app(c).edit().putString("cloud_gid", gid).apply()

    // ── 語言（尚未建立使用者前用 id=0） ──
    fun lang(c: Context): String = lang(c, currentUserId(c))

    fun lang(c: Context, uid: Long): String {
        val fallback = app(c).getString("lang_0", "zh")
        return app(c).getString("lang_$uid", fallback)!!
    }

    fun setLang(c: Context, uid: Long, lang: String) = app(c).edit().putString("lang_$uid", lang).apply()

    fun langChosen(c: Context): Boolean = app(c).contains("lang_0")

    // ── 字級：0 標準、1 大、2 特大 ──
    fun font(c: Context): Int = app(c).getInt("font_" + currentUserId(c), 0)

    fun setFont(c: Context, v: Int) = app(c).edit().putInt("font_" + currentUserId(c), v).apply()

    fun fontScale(level: Int): Float = if (level == 2) 1.35f else if (level == 1) 1.15f else 1f

    // ── 通知開關（每位使用者各自） ──
    const val N_WEEKLY = "weekly"
    const val N_CLAIM = "claim"
    const val N_SCHEDULE = "schedule"

    fun notif(c: Context, uid: Long, kind: String): Boolean = app(c).getBoolean("n_${kind}_$uid", true)

    fun setNotif(c: Context, uid: Long, kind: String, on: Boolean) =
        app(c).edit().putBoolean("n_${kind}_$uid", on).apply()

    // ── 夜間模式時段（分鐘數） ──
    fun nightStart(c: Context): Int = app(c).getInt("night_start", 22 * 60)

    fun nightEnd(c: Context): Int = app(c).getInt("night_end", 6 * 60)

    fun setNight(c: Context, start: Int, end: Int) =
        app(c).edit().putInt("night_start", start).putInt("night_end", end).apply()

    // ── 週報推播（記錄上次推播的週一） ──
    fun lastWeeklyPush(c: Context): Long = app(c).getLong("last_weekly_push", 0)

    fun setLastWeeklyPush(c: Context, weekStart: Long) = app(c).edit().putLong("last_weekly_push", weekStart).apply()

    // ───────── 私人區（只存本機） ─────────
    /** 單一項目的單日上限（FR-05-2）；0 表示不設上限。 */
    fun itemLimit(c: Context, type: String): Int = priv(c).getInt("limit_$type", 0)

    fun setItemLimit(c: Context, type: String, v: Int) = priv(c).edit().putInt("limit_$type", v).apply()

    fun fatigueOn(c: Context): Boolean = priv(c).getBoolean("fatigue_on", true)

    fun setFatigueOn(c: Context, v: Boolean) = priv(c).edit().putBoolean("fatigue_on", v).apply()

    fun lockOn(c: Context): Boolean = priv(c).getBoolean("lock_on", false)

    fun pin(c: Context): String = priv(c).getString("pin", "")!!

    fun setLock(c: Context, on: Boolean, pin: String) =
        priv(c).edit().putBoolean("lock_on", on).putString("pin", if (on) pin else "").apply()

    fun bioOn(c: Context): Boolean = priv(c).getBoolean("bio_on", false)

    fun setBio(c: Context, v: Boolean) = priv(c).edit().putBoolean("bio_on", v).apply()

    /** 疲勞提醒「知道了」：同一條件 3 天內不重複（FR-05-6）。kind = night / limit */
    fun dismissedUntil(c: Context, kind: String): Long = priv(c).getLong("dismiss_$kind", 0)

    fun setDismissedUntil(c: Context, kind: String, t: Long) = priv(c).edit().putLong("dismiss_$kind", t).apply()

    fun notifiedUntil(c: Context, kind: String): Long = priv(c).getLong("notified_$kind", 0)

    fun setNotifiedUntil(c: Context, kind: String, t: Long) = priv(c).edit().putLong("notified_$kind", t).apply()

    fun clearPrivate(c: Context) = priv(c).edit().clear().apply()

    fun clearAll(c: Context) {
        app(c).edit().clear().apply()
        priv(c).edit().clear().apply()
    }
}
