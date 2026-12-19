package com.example.applicationfinal.logic;

import android.content.Context;

import com.example.applicationfinal.data.CareTypes;
import com.example.applicationfinal.data.Db;
import com.example.applicationfinal.data.Prefs;
import com.example.applicationfinal.util.DateUtil;

/** 疲勞提醒判斷（M05）。結果只給照顧者本人看，不寫進群組資料。 */
public final class Fatigue {
    private Fatigue() {}

    public static final String NIGHT = "night";
    public static final String LIMIT = "limit";

    /** 條件一：連續 7 晚，每晚「半夜起來」≥ 2 次（FR-05-1）。今晚還沒結束時，也看到昨晚為止的 7 晚。 */
    public static boolean nightCondition(Context c) {
        Db db = Db.get(c);
        long tonight = DateUtil.nightKey(System.currentTimeMillis());
        return sevenNights(db, tonight) || sevenNights(db, DateUtil.addDays(tonight, -1));
    }

    private static boolean sevenNights(Db db, long lastNight) {
        for (int i = 0; i < 7; i++) {
            long night = DateUtil.addDays(lastNight, -i);
            // 夜晚 = 當日 12:00 到隔日 12:00
            long from = night + 12 * DateUtil.HOUR;
            long to = DateUtil.addDays(night, 1) + 12 * DateUtil.HOUR;
            if (db.count(CareTypes.NIGHT, from, to) < 2) return false;
        }
        return true;
    }

    /** 條件二：今天照顧紀錄超過照顧者自己設定的上限（FR-05-2）。 */
    public static boolean limitCondition(Context c) {
        long today = DateUtil.dayStart(System.currentTimeMillis());
        return Db.get(c).count(today, DateUtil.addDays(today, 1)) > Prefs.dailyLimit(c);
    }

    /** 首頁要顯示的提醒種類；沒有則回傳 null。 */
    public static String active(Context c) {
        if (!Prefs.fatigueOn(c)) return null;
        long now = System.currentTimeMillis();
        if (now >= Prefs.dismissedUntil(c, NIGHT) && nightCondition(c)) return NIGHT;
        if (now >= Prefs.dismissedUntil(c, LIMIT) && limitCondition(c)) return LIMIT;
        return null;
    }

    public static void dismiss(Context c, String kind) {
        Prefs.setDismissedUntil(c, kind, System.currentTimeMillis() + 3 * DateUtil.DAY);
    }
}
