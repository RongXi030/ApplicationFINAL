package com.example.applicationfinal.data;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 設定值。
 * - 「app」：目前使用者、每位使用者自己的語言／字級／通知設定（FR-07-3）。
 * - 「private_local」：照顧者的私人區設定，只存本機、不進群組資料（NFR-09、規格書第 9 節）。
 */
public final class Prefs {
    private Prefs() {}

    private static SharedPreferences app(Context c) {
        return c.getApplicationContext().getSharedPreferences("app", Context.MODE_PRIVATE);
    }

    private static SharedPreferences priv(Context c) {
        return c.getApplicationContext().getSharedPreferences("private_local", Context.MODE_PRIVATE);
    }

    // ── 目前使用者 ──
    public static long currentUserId(Context c) { return app(c).getLong("current_user", 0); }

    public static void setCurrentUser(Context c, long id) { app(c).edit().putLong("current_user", id).apply(); }

    // ── 雲端群組 ID（空字串＝尚未連上雲端） ──
    public static String cloudGid(Context c) { return app(c).getString("cloud_gid", ""); }

    public static void setCloudGid(Context c, String gid) { app(c).edit().putString("cloud_gid", gid).apply(); }

    // ── 語言（尚未建立使用者前用 id=0） ──
    public static String lang(Context c) { return lang(c, currentUserId(c)); }

    public static String lang(Context c, long uid) {
        String fallback = app(c).getString("lang_0", "zh");
        return app(c).getString("lang_" + uid, fallback);
    }

    public static void setLang(Context c, long uid, String lang) { app(c).edit().putString("lang_" + uid, lang).apply(); }

    public static boolean langChosen(Context c) { return app(c).contains("lang_0"); }

    // ── 字級：0 標準、1 大、2 特大 ──
    public static int font(Context c) { return app(c).getInt("font_" + currentUserId(c), 0); }

    public static void setFont(Context c, int v) { app(c).edit().putInt("font_" + currentUserId(c), v).apply(); }

    public static float fontScale(int level) {
        return level == 2 ? 1.35f : level == 1 ? 1.15f : 1f;
    }

    // ── 通知開關（每位使用者各自） ──
    public static final String N_WEEKLY = "weekly";
    public static final String N_CLAIM = "claim";
    public static final String N_SCHEDULE = "schedule";

    public static boolean notif(Context c, long uid, String kind) { return app(c).getBoolean("n_" + kind + "_" + uid, true); }

    public static void setNotif(Context c, long uid, String kind, boolean on) {
        app(c).edit().putBoolean("n_" + kind + "_" + uid, on).apply();
    }

    // ── 夜間模式時段（分鐘數） ──
    public static int nightStart(Context c) { return app(c).getInt("night_start", 22 * 60); }

    public static int nightEnd(Context c) { return app(c).getInt("night_end", 6 * 60); }

    public static void setNight(Context c, int start, int end) {
        app(c).edit().putInt("night_start", start).putInt("night_end", end).apply();
    }

    // ── 週報推播（記錄上次推播的週一） ──
    public static long lastWeeklyPush(Context c) { return app(c).getLong("last_weekly_push", 0); }

    public static void setLastWeeklyPush(Context c, long weekStart) { app(c).edit().putLong("last_weekly_push", weekStart).apply(); }

    // ───────── 私人區（只存本機） ─────────
    /** 單一項目的單日上限（FR-05-2）；0 表示不設上限。 */
    public static int itemLimit(Context c, String type) { return priv(c).getInt("limit_" + type, 0); }

    public static void setItemLimit(Context c, String type, int v) { priv(c).edit().putInt("limit_" + type, v).apply(); }

    public static boolean fatigueOn(Context c) { return priv(c).getBoolean("fatigue_on", true); }

    public static void setFatigueOn(Context c, boolean v) { priv(c).edit().putBoolean("fatigue_on", v).apply(); }

    public static boolean lockOn(Context c) { return priv(c).getBoolean("lock_on", false); }

    public static String pin(Context c) { return priv(c).getString("pin", ""); }

    public static void setLock(Context c, boolean on, String pin) {
        priv(c).edit().putBoolean("lock_on", on).putString("pin", on ? pin : "").apply();
    }

    public static boolean bioOn(Context c) { return priv(c).getBoolean("bio_on", false); }

    public static void setBio(Context c, boolean v) { priv(c).edit().putBoolean("bio_on", v).apply(); }

    /** 疲勞提醒「知道了」：同一條件 3 天內不重複（FR-05-6）。kind = night / limit */
    public static long dismissedUntil(Context c, String kind) { return priv(c).getLong("dismiss_" + kind, 0); }

    public static void setDismissedUntil(Context c, String kind, long t) { priv(c).edit().putLong("dismiss_" + kind, t).apply(); }

    public static long notifiedUntil(Context c, String kind) { return priv(c).getLong("notified_" + kind, 0); }

    public static void setNotifiedUntil(Context c, String kind, long t) { priv(c).edit().putLong("notified_" + kind, t).apply(); }

    public static void clearPrivate(Context c) { priv(c).edit().clear().apply(); }

    public static void clearAll(Context c) {
        app(c).edit().clear().apply();
        priv(c).edit().clear().apply();
    }
}
