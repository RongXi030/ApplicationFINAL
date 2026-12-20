package com.example.applicationfinal.data

import android.content.Context
import com.example.applicationfinal.R

/** 照顧項目定義（FR-01-1、FR-01-7）。 */
object CareTypes {
    const val NIGHT = "night"
    const val MED = "med"
    const val FEED = "feed"
    const val DIAPER = "diaper"
    const val TURN = "turn"
    const val BATH = "bath"
    const val CLINIC = "clinic"
    const val OTHER = "other"

    /** 首頁 8 個主項目（週報圖表也用這個順序）。 */
    @JvmField
    val MAIN = arrayOf(NIGHT, MED, FEED, DIAPER, TURN, BATH, CLINIC, OTHER)

    /** 首頁 2 欄格狀的 6 項（半夜起來在最上方、其他在最下方）。 */
    @JvmField
    val GRID = arrayOf(MED, FEED, DIAPER, TURN, BATH, CLINIC)

    /** 夜間模式下半部的 3 個常用項目。 */
    @JvmField
    val NIGHT_QUICK = arrayOf(DIAPER, TURN, MED)

    /** 「其他」選單子項。 */
    @JvmField
    val SUBS = arrayOf("rehab", "company", "clean", "fall", "misc")

    fun emoji(key: String?): String = when (key) {
        NIGHT -> "🌙"
        MED -> "💊"
        FEED -> "🍚"
        DIAPER -> "🧷"
        TURN -> "🔄"
        BATH -> "🛁"
        CLINIC -> "🏥"
        "rehab" -> "🦵"
        "company" -> "🤝"
        "clean" -> "🧹"
        "fall" -> "⚠️"
        else -> "➕"
    }

    fun label(c: Context, key: String?): String {
        val id = when (key) {
            NIGHT -> R.string.care_night
            MED -> R.string.care_med
            FEED -> R.string.care_feed
            DIAPER -> R.string.care_diaper
            TURN -> R.string.care_turn
            BATH -> R.string.care_bath
            CLINIC -> R.string.care_clinic
            "rehab" -> R.string.sub_rehab
            "company" -> R.string.sub_company
            "clean" -> R.string.sub_clean
            "fall" -> R.string.sub_fall
            "misc" -> R.string.sub_misc
            else -> R.string.care_other
        }
        return c.getString(id)
    }

    /** 紀錄顯示名稱：「其他」有子項時顯示子項。 */
    fun recordLabel(c: Context, r: Models.CareRecord): String {
        if (OTHER == r.type && r.sub != null) return label(c, r.sub)
        return label(c, r.type)
    }

    fun recordEmoji(r: Models.CareRecord): String {
        if (OTHER == r.type && r.sub != null) return emoji(r.sub)
        return emoji(r.type)
    }
}
