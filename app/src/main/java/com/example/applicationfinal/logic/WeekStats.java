package com.example.applicationfinal.logic;

import android.content.Context;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.CareTypes;
import com.example.applicationfinal.data.Db;
import com.example.applicationfinal.data.Models;
import com.example.applicationfinal.util.DateUtil;

/**
 * 週報統計（M02）。由照顧紀錄即時統計，不另存資料。
 * 只統計「照顧量」，不依記錄者分組，因此不會比較家人之間誰做得多（FR-02-4）。
 */
public class WeekStats {
    public final long weekStart;
    /** [項目][星期一..日] */
    public final int[][] daily = new int[CareTypes.MAIN.length][7];
    public final int[] totals = new int[CareTypes.MAIN.length];
    public final int[] prevTotals = new int[CareTypes.MAIN.length];
    /** 每晚半夜起來次數（以夜晚歸屬，週一晚…週日晚）。 */
    public final int[] nights = new int[7];
    public int total, prevTotal;

    public WeekStats(Context c, long weekStart) {
        this.weekStart = weekStart;
        Db db = Db.get(c);
        int ni = index(CareTypes.NIGHT);
        long end = DateUtil.addDays(weekStart, 7);
        for (Models.CareRecord r : db.records(weekStart, end)) {
            int t = index(r.type);
            if (t < 0 || t == ni) continue; // 半夜起來另外依「夜晚」歸屬
            daily[t][DateUtil.dayIndexInWeek(r.ts)]++;
            totals[t]++;
            total++;
        }
        // 半夜起來：週一 12:00 到下週一 12:00，凌晨的紀錄算前一晚
        for (Models.CareRecord r : db.records(weekStart + 12 * DateUtil.HOUR, end + 12 * DateUtil.HOUR)) {
            if (!CareTypes.NIGHT.equals(r.type)) continue;
            int i = nightIndex(weekStart, r.ts);
            if (i < 0 || i >= 7) continue;
            nights[i]++;
            daily[ni][i]++;
            totals[ni]++;
            total++;
        }
        long prevStart = DateUtil.addDays(weekStart, -7);
        for (Models.CareRecord r : db.records(prevStart, weekStart + 12 * DateUtil.HOUR)) {
            int t = index(r.type);
            if (t < 0) continue;
            if (t == ni) {
                int i = nightIndex(prevStart, r.ts);
                if (i < 0 || i >= 7) continue;
            } else if (r.ts >= weekStart) {
                continue;
            }
            prevTotals[t]++;
            prevTotal++;
        }
    }

    private static int nightIndex(long weekStart, long ts) {
        return (int) Math.round((DateUtil.nightKey(ts) - weekStart) / (double) DateUtil.DAY);
    }

    public static int index(String type) {
        for (int i = 0; i < CareTypes.MAIN.length; i++) if (CareTypes.MAIN[i].equals(type)) return i;
        return -1;
    }

    public int nightTotal() {
        return totals[index(CareTypes.NIGHT)];
    }

    /** 朗讀用的日期：「12 月 7 日」。寫成「12/7」時語音會念成分數。 */
    static String spokenDate(Context c, long ms) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setTimeInMillis(ms);
        return c.getString(R.string.speak_date, cal.get(java.util.Calendar.MONTH) + 1, cal.get(java.util.Calendar.DAY_OF_MONTH));
    }

    /** 給語音朗讀與 LINE 分享的文字摘要。 */
    public String summary(Context c, String elder) {
        StringBuilder sb = new StringBuilder();
        sb.append(c.getString(R.string.week_speak_intro, spokenDate(c, weekStart),
                spokenDate(c, DateUtil.addDays(weekStart, 6)), elder, total));
        for (int i = 0; i < CareTypes.MAIN.length; i++) {
            if (totals[i] == 0) continue;
            sb.append(c.getString(R.string.week_speak_item, CareTypes.label(c, CareTypes.MAIN[i]), totals[i]));
        }
        int nightNights = 0;
        for (int n : nights) if (n > 0) nightNights++;
        sb.append(c.getString(R.string.week_speak_night, nightNights, nightTotal()));
        int diff = total - prevTotal;
        if (diff > 0) sb.append(c.getString(R.string.week_speak_more, diff));
        else if (diff < 0) sb.append(c.getString(R.string.week_speak_less, -diff));
        else sb.append(c.getString(R.string.week_speak_same));
        return sb.toString();
    }
}
