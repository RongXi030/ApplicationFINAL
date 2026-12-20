package com.example.applicationfinal.logic

import com.example.applicationfinal.data.CareTypes
import com.example.applicationfinal.data.Models
import com.example.applicationfinal.util.DateUtil
import org.json.JSONArray
import org.json.JSONObject

/**
 * 每日例行設定與首頁「今日進度」（FR-01-10～15）。
 * 設定以 JSON 存在群組資料裡（雲端同步，家人接手也能沿用）；進度格狀態由當天紀錄即時算出，不另存。
 * <pre>
 * {"items":{"med":15,"feed":7,"bath":4},          ← 每個定時項目要做的時段（位元 0 早上、1 中午、2 晚上、3 睡前）
 *  "ranges":[[360,600],[660,840],[1020,1200],[1200,1380]],   ← 各時段的開始／結束（當天第幾分鐘）
 *  "interval":{"diaper":0,"turn":0}}               ← 距上次多久變橘色（小時，0＝不提醒）
 * </pre>
 */
class Routine private constructor() {

    /** 定時項目 → 時段位元遮罩；沒有在裡面的項目不放進進度格。保持 CANDIDATES 的順序。 */
    @JvmField
    val items = LinkedHashMap<String, Int>()

    @JvmField
    val ranges = arrayOf(
        intArrayOf(6 * 60, 10 * 60), intArrayOf(11 * 60, 14 * 60),
        intArrayOf(17 * 60, 20 * 60), intArrayOf(20 * 60, 23 * 60)
    )

    @JvmField
    val interval = LinkedHashMap<String, Int>()

    init {
        for (t in TIMERS) interval[t] = 0
    }

    /** 一格的狀態與（已完成時）那筆紀錄。 */
    class Cell {
        @JvmField
        var state = 0

        @JvmField
        var record: Models.CareRecord? = null
    }

    companion object {
        const val SLOTS = 4

        /** 可以放進進度格的定時項目。 */
        @JvmField
        val CANDIDATES = arrayOf(CareTypes.MED, CareTypes.FEED, CareTypes.BATH)

        /** 計時卡（不定時項目）。 */
        @JvmField
        val TIMERS = arrayOf(CareTypes.DIAPER, CareTypes.TURN)

        const val NOT_NEEDED = 0
        const val DONE = 1
        const val DUE = 2
        const val LATER = 3

        /** 預設：餵藥四個時段、餵食三餐、洗澡晚上；換尿布與翻身不預設間隔（由照顧者依醫護建議設定）。 */
        @JvmStatic
        fun defaults(): Routine {
            val r = Routine()
            r.items[CareTypes.MED] = 0b1111
            r.items[CareTypes.FEED] = 0b0111
            r.items[CareTypes.BATH] = 0b0100
            return r
        }

        @JvmStatic
        fun parse(json: String?): Routine {
            if (json == null || json.isEmpty()) return defaults()
            return try {
                val o = JSONObject(json)
                val r = Routine()
                val it = o.optJSONObject("items")
                if (it != null) {
                    for (t in CANDIDATES) if (it.has(t)) r.items[t] = it.getInt(t) and 0b1111
                }
                val rg = o.optJSONArray("ranges")
                if (rg != null) {
                    var i = 0
                    while (i < SLOTS && i < rg.length()) {
                        val a = rg.getJSONArray(i)
                        r.ranges[i][0] = a.getInt(0)
                        r.ranges[i][1] = a.getInt(1)
                        i++
                    }
                }
                val iv = o.optJSONObject("interval")
                if (iv != null) for (t in TIMERS) r.interval[t] = Math.max(0, iv.optInt(t, 0))
                r
            } catch (e: Exception) {
                defaults()
            }
        }

        /** 從進度格的格子按下去記錄時，紀錄的 sub 記下時段（"slot0"～"slot3"），提早或補記都算進那一格。 */
        @JvmStatic
        fun slotTag(slot: Int): String = "slot$slot"
    }

    fun toJson(): String {
        return try {
            val o = JSONObject()
            val it = JSONObject()
            for ((k, v) in items) it.put(k, v)
            o.put("items", it)
            val rg = JSONArray()
            for (r in ranges) rg.put(JSONArray().put(r[0]).put(r[1]))
            o.put("ranges", rg)
            val iv = JSONObject()
            for ((k, v) in interval) iv.put(k, v)
            o.put("interval", iv)
            o.toString()
        } catch (e: Exception) {
            ""
        }
    }

    fun has(item: String): Boolean = items.containsKey(item)

    fun needs(item: String, slot: Int): Boolean {
        val m = items[item]
        return m != null && (m and (1 shl slot)) != 0
    }

    fun setItem(item: String, on: Boolean) {
        if (!on) {
            items.remove(item)
            return
        }
        if (has(item)) return
        // 依 CANDIDATES 順序重排，畫面上的列順序固定
        val copy = LinkedHashMap(items)
        items.clear()
        for (t in CANDIDATES) {
            if (t == item) items[t] = if (defaults().items.containsKey(t)) defaults().items[t]!! else 0b0001
            else if (copy.containsKey(t)) items[t] = copy[t]!!
        }
    }

    fun setSlot(item: String, slot: Int, on: Boolean) {
        val m = items[item] ?: return
        items[item] = if (on) (m or (1 shl slot)) else (m and (1 shl slot).inv())
    }

    /** 有要做任何時段的項目（列）。 */
    fun rowVisible(item: String): Boolean {
        val m = items[item]
        return m != null && m != 0
    }

    /**
     * 沒有指定時段的紀錄，依時間放進「最近一個已開始的時段」：
     * 例如早上 06:00–10:00、中午 11:00 開始，10:30 記錄餵藥算早上。比第一個時段還早算第一個時段。
     */
    fun slotFor(ts: Long): Int {
        val m = DateUtil.minutesOfDay(ts)
        var best = 0
        for (i in 0 until SLOTS) if (ranges[i][0] <= m) best = i
        return best
    }

    fun slotOf(r: Models.CareRecord): Int {
        val sub = r.sub
        if (sub != null && sub.startsWith("slot")) {
            try {
                val s = Integer.parseInt(sub.substring(4))
                if (s >= 0 && s < SLOTS) return s
            } catch (ignored: NumberFormatException) {
            }
        }
        return slotFor(r.ts)
    }

    /** 算出今天的進度格：[項目][時段]。records 為今天的紀錄。 */
    fun grid(records: List<Models.CareRecord>, now: Long): Array<Array<Cell>> {
        val rows = items.keys.toTypedArray()
        val nowMin = DateUtil.minutesOfDay(now)
        val g = Array(rows.size) { i ->
            Array(SLOTS) { s ->
                val c = Cell()
                if (!needs(rows[i], s)) c.state = NOT_NEEDED
                else c.state = if (nowMin >= ranges[s][1]) DUE else LATER
                c
            }
        }
        for (r in records) {
            for (i in rows.indices) {
                if (rows[i] != r.type) continue
                val s = slotOf(r)
                val c = g[i][s]
                if (c.state == NOT_NEEDED) continue
                // 同一格有多筆時顯示最早那筆
                if (c.record == null || r.ts < c.record!!.ts) c.record = r
                c.state = DONE
            }
        }
        return g
    }

    fun rows(): Array<String> = items.keys.toTypedArray()

    /** 計時卡是否已超過設定的間隔（lastTs=0 表示從沒記錄過，不變色）。 */
    fun overdue(timer: String, lastTs: Long, now: Long): Boolean {
        val h = interval[timer]
        return h != null && h > 0 && lastTs > 0 && now - lastTs > h * DateUtil.HOUR
    }
}
