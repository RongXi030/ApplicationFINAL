package com.example.applicationfinal.data;

/** 資料模型（對應規格書第 9 節：使用者、照顧群組、照顧紀錄、班表時段、交接筆記）。 */
public final class Models {
    private Models() {}

    public static final String ROLE_CAREGIVER = "caregiver";
    public static final String ROLE_FAMILY = "family";

    public static class User {
        public long id;
        public String nickname;
        public String role;

        public boolean isCaregiver() { return ROLE_CAREGIVER.equals(role); }
    }

    public static class Group {
        public long id;
        public String elder;
        public long caregiverId;
        public String code;
        public long codeExpiry;
    }

    public static class CareRecord {
        public long id;
        public String type;     // CareTypes key
        public String sub;      // 「其他」子項，可為 null
        public long ts;
        public long recorderId;
        public String memoPath; // 語音備註檔案，可為 null
    }

    /** 時段別：0 上午、1 下午、2 晚上、3 全天 */
    public static class Slot {
        public long id;
        public String date;     // yyyy-MM-dd
        public int period;
        public long series;     // 每週重複的系列 ID，0 表示不重複
        public long claimerId;  // 0 表示尚無人認領
        public boolean reminded;
        public boolean withNotes;

        public boolean isClaimed() { return claimerId != 0; }
    }

    /** 分類：0 習慣、1 用藥、2 注意事項 */
    public static class Note {
        public long id;
        public int category;
        public String content;
        public long updated;
    }
}
