package com.example.applicationfinal.data;

import android.content.Context;

import com.example.applicationfinal.R;

/** 照顧項目定義（FR-01-1、FR-01-7）。 */
public final class CareTypes {
    private CareTypes() {}

    public static final String NIGHT = "night";
    public static final String MED = "med";
    public static final String FEED = "feed";
    public static final String DIAPER = "diaper";
    public static final String TURN = "turn";
    public static final String BATH = "bath";
    public static final String CLINIC = "clinic";
    public static final String OTHER = "other";

    /** 首頁 8 個主項目（週報圖表也用這個順序）。 */
    public static final String[] MAIN = {NIGHT, MED, FEED, DIAPER, TURN, BATH, CLINIC, OTHER};

    /** 首頁 2 欄格狀的 6 項（半夜起來在最上方、其他在最下方）。 */
    public static final String[] GRID = {MED, FEED, DIAPER, TURN, BATH, CLINIC};

    /** 夜間模式下半部的 3 個常用項目。 */
    public static final String[] NIGHT_QUICK = {DIAPER, TURN, MED};

    /** 「其他」選單子項。 */
    public static final String[] SUBS = {"rehab", "company", "clean", "fall", "misc"};

    public static String emoji(String key) {
        switch (key) {
            case NIGHT: return "🌙";
            case MED: return "💊";
            case FEED: return "🍚";
            case DIAPER: return "🧷";
            case TURN: return "🔄";
            case BATH: return "🛁";
            case CLINIC: return "🏥";
            case "rehab": return "🦵";
            case "company": return "🤝";
            case "clean": return "🧹";
            case "fall": return "⚠️";
            default: return "➕";
        }
    }

    public static String label(Context c, String key) {
        int id;
        switch (key) {
            case NIGHT: id = R.string.care_night; break;
            case MED: id = R.string.care_med; break;
            case FEED: id = R.string.care_feed; break;
            case DIAPER: id = R.string.care_diaper; break;
            case TURN: id = R.string.care_turn; break;
            case BATH: id = R.string.care_bath; break;
            case CLINIC: id = R.string.care_clinic; break;
            case "rehab": id = R.string.sub_rehab; break;
            case "company": id = R.string.sub_company; break;
            case "clean": id = R.string.sub_clean; break;
            case "fall": id = R.string.sub_fall; break;
            case "misc": id = R.string.sub_misc; break;
            default: id = R.string.care_other; break;
        }
        return c.getString(id);
    }

    /** 紀錄顯示名稱：「其他」有子項時顯示子項。 */
    public static String recordLabel(Context c, Models.CareRecord r) {
        if (OTHER.equals(r.type) && r.sub != null) return label(c, r.sub);
        return label(c, r.type);
    }

    public static String recordEmoji(Models.CareRecord r) {
        if (OTHER.equals(r.type) && r.sub != null) return emoji(r.sub);
        return emoji(r.type);
    }
}
