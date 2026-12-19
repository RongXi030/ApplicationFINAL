package com.example.applicationfinal.logic;

import android.content.Context;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.Db;
import com.example.applicationfinal.data.Models;
import com.example.applicationfinal.util.DateUtil;

/** 班表時段的共用邏輯（M04）。 */
public final class SlotUtil {
    private SlotUtil() {}

    public static final int MORNING = 0, AFTERNOON = 1, EVENING = 2, FULL = 3;

    public static final int STATUS_PENDING = 0, STATUS_CLAIMED = 1, STATUS_DONE = 2;

    public static String period(Context c, int p) {
        switch (p) {
            case MORNING: return c.getString(R.string.period_morning);
            case AFTERNOON: return c.getString(R.string.period_afternoon);
            case EVENING: return c.getString(R.string.period_evening);
            default: return c.getString(R.string.period_full);
        }
    }

    public static int startHour(int p) {
        return p == AFTERNOON ? 13 : p == EVENING ? 18 : 8;
    }

    public static int endHour(int p) {
        return p == MORNING ? 12 : p == AFTERNOON ? 18 : p == EVENING ? 22 : 20;
    }

    public static long start(Models.Slot s) {
        return DateUtil.parseIso(s.date) + startHour(s.period) * DateUtil.HOUR;
    }

    public static long end(Models.Slot s) {
        return DateUtil.parseIso(s.date) + endHour(s.period) * DateUtil.HOUR;
    }

    public static int status(Models.Slot s) {
        if (System.currentTimeMillis() >= end(s)) return s.isClaimed() ? STATUS_DONE : STATUS_PENDING;
        return s.isClaimed() ? STATUS_CLAIMED : STATUS_PENDING;
    }

    public static boolean isPast(Models.Slot s) {
        return System.currentTimeMillis() >= end(s);
    }

    /** 「週六 12/26 全天」 */
    public static String title(Context c, Models.Slot s) {
        long d = DateUtil.parseIso(s.date);
        String[] wk = c.getResources().getStringArray(R.array.weekdays);
        return wk[DateUtil.dayIndexInWeek(d)] + " " + DateUtil.md(d) + " " + period(c, s.period);
    }

    public static String statusText(Context c, Db db, Models.Slot s) {
        switch (status(s)) {
            case STATUS_DONE: return c.getString(R.string.slot_done, db.nickname(s.claimerId));
            case STATUS_CLAIMED: return c.getString(R.string.slot_claimed, db.nickname(s.claimerId));
            default: return isPast(s) ? c.getString(R.string.slot_expired) : c.getString(R.string.slot_pending);
        }
    }

    /** 3 天內仍無人認領，且尚未再提醒過（FR-04-4，每時段限 1 次）。 */
    public static boolean canRemind(Models.Slot s) {
        long now = System.currentTimeMillis();
        long st = start(s);
        return !s.isClaimed() && !s.reminded && st > now && st - now <= 3 * DateUtil.DAY;
    }

    /** 認領者可在 24 小時前取消（FR-04-6）。 */
    public static boolean canCancel(Models.Slot s) {
        return s.isClaimed() && start(s) - System.currentTimeMillis() >= 24 * DateUtil.HOUR;
    }
}
