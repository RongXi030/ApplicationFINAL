package com.example.applicationfinal.data

/** 資料模型（對應規格書第 9 節：使用者、照顧群組、照顧紀錄、班表時段、交接筆記）。 */
object Models {
    const val ROLE_CAREGIVER = "caregiver"
    const val ROLE_FAMILY = "family"

    class User {
        var id: Long = 0
        var nickname: String? = null
        var role: String? = null

        fun isCaregiver(): Boolean = ROLE_CAREGIVER == role
    }

    class Group {
        var id: Long = 0
        var elder: String? = null
        var caregiverId: Long = 0
        var code: String? = null
        var codeExpiry: Long = 0
    }

    class CareRecord {
        var id: Long = 0
        var type: String? = null     // CareTypes key
        var sub: String? = null      // 「其他」子項，可為 null
        var ts: Long = 0
        var recorderId: Long = 0
        var memoPath: String? = null // 語音備註檔案，可為 null
    }

    /** 時段別：0 上午、1 下午、2 晚上、3 全天 */
    class Slot {
        var id: Long = 0
        var date: String? = null     // yyyy-MM-dd
        var period: Int = 0
        var series: Long = 0         // 每週重複的系列 ID，0 表示不重複
        var claimerId: Long = 0      // 0 表示尚無人認領
        var reminded = false
        var withNotes = false

        fun isClaimed(): Boolean = claimerId != 0L
    }

    /** 分類：0 習慣、1 用藥、2 注意事項 */
    class Note {
        var id: Long = 0
        var category: Int = 0
        var content: String? = null
        var updated: Long = 0
    }
}
