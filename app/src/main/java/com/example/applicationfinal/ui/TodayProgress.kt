package com.example.applicationfinal.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.example.applicationfinal.R
import com.example.applicationfinal.data.CareTypes
import com.example.applicationfinal.data.Db
import com.example.applicationfinal.logic.Routine
import com.example.applicationfinal.util.DateUtil
import com.google.android.material.card.MaterialCardView

/**
 * 首頁「今日進度」：定時項目的進度格＋不定時項目的計時卡（S03、FR-01-10～15）。
 * 照顧者端可點擊記錄；家人端唯讀，只顯示已完成的格子與時間，不顯示「該做了」與超過間隔的橘色（FR-01-15）。
 */
object TodayProgress {
    const val DONE_BG = 0xFFDFF2E3.toInt()
    const val DONE_LINE = 0xFF43A047.toInt()
    const val DUE_BG = 0xFFFFF3DC.toInt()
    const val DUE_LINE = 0xFFF0A020.toInt()
    const val LATER_BG = 0xFFEEEEEE.toInt()

    fun interface CellClick {
        fun on(item: String, slot: Int, cell: Routine.Cell, v: View)
    }

    fun interface RowClick {
        fun on(item: String, v: View)
    }

    /** 進度格。readOnly=true 時（家人端）沒有點擊、沒有橘色。 */
    fun grid(
        c: Context, r: Routine, g: Array<Array<Routine.Cell>>, readOnly: Boolean,
        cellClick: CellClick?, rowClick: RowClick?
    ): View {
        val box = Ui.vbox(c)
        box.addView(Ui.h2(c, c.getString(R.string.prog_title)))
        val names = c.resources.getStringArray(R.array.routine_slots)
        val labelW = Ui.dp(c, 76)

        val head = Ui.hbox(c)
        head.addView(View(c), Ui.lp(labelW, 1))
        for (n in names) {
            val t = Ui.text(c, n, 18, Ui.SUB, false)
            t.gravity = Gravity.CENTER
            t.maxLines = 1
            head.addView(t, Ui.weight(1f))
        }
        box.addView(head, Ui.withMargins(Ui.matchWrap(), c, 0, 10, 0, 2))

        val rows = r.rows()
        var any = false
        for (i in rows.indices) {
            val item = rows[i]
            if (!r.rowVisible(item)) continue
            any = true
            val row = Ui.hbox(c)
            val label = Ui.text(c, CareTypes.label(c, item), 19, Ui.TEXT, true)
            label.minHeight = Ui.dp(c, 56)
            label.gravity = Gravity.CENTER_VERTICAL
            if (!readOnly) {
                label.setTextColor(Ui.PRIMARY)
                label.contentDescription = c.getString(R.string.prog_row_a11y, CareTypes.label(c, item))
                label.setOnClickListener { v -> rowClick!!.on(item, v) }
            }
            row.addView(label, Ui.lp(labelW, ViewGroup.LayoutParams.WRAP_CONTENT))
            for (s in 0 until Routine.SLOTS) {
                val cell = g[i][s]
                val v = cell(c, cell, readOnly, names[s], CareTypes.label(c, item))
                val slot = s
                if (!readOnly && cell.state != Routine.NOT_NEEDED) v.setOnClickListener { x -> cellClick!!.on(item, slot, cell, x) }
                row.addView(v, Ui.withMargins(LinearLayout.LayoutParams(0, Ui.dp(c, 56), 1f), c, 3, 0, 3, 0))
            }
            box.addView(row, Ui.withMargins(Ui.matchWrap(), c, 0, 6, 0, 0))
        }
        if (!any) box.addView(Ui.sub(c, c.getString(R.string.prog_no_items)), Ui.withMargins(Ui.matchWrap(), c, 0, 6, 0, 0))
        return Ui.cardWith(c, Ui.WHITE, box)
    }

    private fun cell(c: Context, cell: Routine.Cell, readOnly: Boolean, slotName: String, itemName: String): View {
        val t = Ui.text(c, "", 18, Ui.TEXT, true)
        t.gravity = Gravity.CENTER
        t.maxLines = 1
        var st = cell.state
        if (readOnly && st == Routine.DUE) st = Routine.LATER // 家人端不顯示「該做了」
        val rad = Ui.dp(c, 12).toFloat()
        when (st) {
            Routine.DONE -> {
                t.text = DateUtil.hm(cell.record!!.ts)
                t.background = box(DONE_BG, DONE_LINE, Ui.dp(c, 2), rad)
                t.contentDescription = slotName + " " + itemName + " " + DateUtil.hm(cell.record!!.ts)
            }
            Routine.DUE -> {
                t.setText(R.string.prog_due)
                t.setTextSize(18f)
                t.background = box(DUE_BG, DUE_LINE, Ui.dp(c, 3), rad)
                t.contentDescription = slotName + " " + itemName + " " + c.getString(R.string.prog_due)
            }
            Routine.LATER -> {
                t.background = box(LATER_BG, 0, 0, rad)
                t.contentDescription = "$slotName $itemName"
            }
            else -> t.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        return t
    }

    private fun box(bg: Int, line: Int, width: Int, rad: Float): GradientDrawable {
        val d = Ui.rounded(bg, rad)
        if (width > 0) d.setStroke(width, line)
        return d
    }

    /** 計時卡：大字顯示距上次多久，卡片本身就是記錄按鈕。回傳的卡片 tag 是一個可以每分鐘呼叫的更新器。 */
    fun timerCard(c: Context, r: Routine, type: String, readOnly: Boolean, click: View.OnClickListener?): MaterialCardView {
        val inner = Ui.vbox(c)
        inner.addView(Ui.text(c, CareTypes.emoji(type) + " " + CareTypes.label(c, type), 20, Ui.TEXT, true))
        val since = Ui.text(c, "", 19, Ui.TEXT, false)
        inner.addView(since, Ui.withMargins(Ui.matchWrap(), c, 0, 6, 0, 0))
        val hint = Ui.text(c, "", 18, Ui.SUB, false)
        if (!readOnly) inner.addView(hint, Ui.withMargins(Ui.matchWrap(), c, 0, 2, 0, 0))
        val card = Ui.card(c, Ui.WHITE)
        val p = Ui.dp(c, 14)
        inner.setPadding(p, p, p, p)
        card.addView(inner)
        card.minimumHeight = Ui.dp(c, 96)
        if (!readOnly) card.setOnClickListener(click)
        val update = Runnable {
            val now = System.currentTimeMillis()
            val last = Db.get(c).lastTs(type)
            val s = if (last == 0L) c.getString(R.string.prog_never) else c.getString(R.string.prog_since, elapsed(c, now - last))
            since.text = s
            val over = !readOnly && r.overdue(type, last, now)
            hint.setText(if (over) R.string.prog_over else R.string.prog_tap)
            hint.setTextColor(if (over) 0xFFB26A00.toInt() else Ui.SUB)
            card.strokeColor = if (over) DUE_LINE else Ui.LINE
            card.strokeWidth = Ui.dp(c, if (over) 3 else 1)
            card.setCardBackgroundColor(if (over) DUE_BG else Ui.WHITE)
            card.contentDescription = CareTypes.label(c, type) + "，" + s + (if (readOnly) "" else "，" + hint.text)
        }
        update.run()
        card.tag = update
        return card
    }

    internal fun elapsed(c: Context, ms: Long): String {
        val min = Math.max(0L, ms / 60_000)
        if (min >= 48 * 60) return c.getString(R.string.prog_days, (min / (24 * 60)).toInt())
        if (min < 60) return c.getString(R.string.prog_m, min.toInt())
        return c.getString(R.string.prog_hm, (min / 60).toInt(), (min % 60).toInt())
    }

    /** 進度格目前的狀態摘要；變了才需要重畫（例如時段結束，格子變橘色）。 */
    fun signature(r: Routine, g: Array<Array<Routine.Cell>>, db: Db, now: Long): String {
        val sb = StringBuilder()
        for (row in g) for (cell in row) sb.append(cell.state)
        for (t in Routine.TIMERS) sb.append(if (r.overdue(t, db.lastTs(t), now)) 'o' else '-')
        return sb.toString()
    }

    fun compute(db: Db, r: Routine, now: Long): Array<Array<Routine.Cell>> {
        val today = DateUtil.dayStart(now)
        val list = db.records(today, DateUtil.addDays(today, 1))
        return r.grid(list, now)
    }
}
