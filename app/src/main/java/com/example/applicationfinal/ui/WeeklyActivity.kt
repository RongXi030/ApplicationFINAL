package com.example.applicationfinal.ui

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.applicationfinal.R
import com.example.applicationfinal.data.CareTypes
import com.example.applicationfinal.logic.WeekStats
import com.example.applicationfinal.util.DateUtil
import com.example.applicationfinal.util.ShareUtil
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * S07 週報（照顧者與家人共用）。預設顯示上週（每週一自動產生，FR-02-1），
 * 只呈現照顧量，不顯示誰做得比較多（FR-02-4）。
 */
class WeeklyActivity : BaseActivity() {

    private var week: Long = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        val thisWeek = DateUtil.weekStart(System.currentTimeMillis())
        week = savedInstanceState?.getLong("week") ?: intent.getLongExtra("week", DateUtil.addDays(thisWeek, -7))
        super.onCreate(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("week", week)
    }

    private fun thisWeek(): Long = DateUtil.weekStart(System.currentTimeMillis())

    override fun render() {
        val st = WeekStats(this, week)
        val elder = db.group()!!.elder

        val speakBtn = Ui.speaker(this) { speak(st.summary(this, elder)) }
        val langBtn = Ui.flat(this, if ("vi" == lang()) "中文" else "VI") {
            db.setUserLang(me.id, if ("vi" == lang()) "zh" else "vi") // 只影響自己
            recreate()
        }
        langBtn.contentDescription = getString(R.string.language)
        val top = topBar(getString(R.string.week_title), false, speakBtn, langBtn)

        val p = page()

        // 週次切換
        val nav = Ui.hbox(this)
        val prev = Ui.secondary(this, "‹") {
            week = DateUtil.addDays(week, -7)
            render()
        }
        prev.contentDescription = getString(R.string.prev_week)
        nav.addView(prev, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 56)))
        val mid = Ui.vbox(this)
        mid.gravity = Gravity.CENTER
        val range = Ui.h2(this, DateUtil.md(week) + " – " + DateUtil.md(DateUtil.addDays(week, 6)))
        range.gravity = Gravity.CENTER
        mid.addView(range)
        val tag = if (week == thisWeek()) getString(R.string.week_current)
        else if (week == DateUtil.addDays(thisWeek(), -7)) getString(R.string.week_last) else ""
        if (tag.isNotEmpty()) {
            val tg = Ui.sub(this, tag)
            tg.gravity = Gravity.CENTER
            mid.addView(tg)
        }
        nav.addView(mid, Ui.weight(1f))
        val next = Ui.secondary(this, "›") {
            week = DateUtil.addDays(week, 7)
            render()
        }
        next.contentDescription = getString(R.string.next_week)
        next.isEnabled = week < thisWeek()
        nav.addView(next, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 56)))
        add(p, nav, 4)

        // 總量卡片
        val sum = Ui.vbox(this)
        sum.addView(Ui.text(this, getString(R.string.week_total_title, elder), 18, Ui.SUB, false))
        val big = Ui.hbox(this)
        big.addView(Ui.text(this, st.total.toString(), 44, Ui.PRIMARY, true))
        big.addView(Ui.text(this, "  " + getString(R.string.times), 20, Ui.TEXT, false))
        big.addView(Ui.gap(this, 1), Ui.weight(1f))
        big.addView(delta(st.total - st.prevTotal, 20f))
        sum.addView(big)
        sum.addView(Ui.text(this, getString(R.string.week_night_summary, st.nightTotal()), 20, Ui.TEXT, true))
        add(p, Ui.cardWith(this, Ui.WHITE, sum), 12)

        // 各項次數長條圖（點長條看每日次數）
        add(p, Ui.h2(this, getString(R.string.week_items)), 20)
        add(p, Ui.sub(this, getString(R.string.week_items_hint)), 2)
        val chart = Ui.vbox(this)
        var max = 1
        for (v in st.totals) max = Math.max(max, v)
        for (i in CareTypes.MAIN.indices) {
            chart.addView(barRow(st, i, max), Ui.withMargins(Ui.matchWrap(), this, 0, 6, 0, 6))
        }
        add(p, Ui.cardWith(this, Ui.WHITE, chart), 8)

        // 每晚半夜起來折線圖
        add(p, Ui.h2(this, getString(R.string.week_nights)), 20)
        val line = LineChartView(this)
        line.setData(st.nights, resources.getStringArray(R.array.weekdays_short), 0xFF3D5A80.toInt(), false)
        add(p, Ui.cardWith(this, Ui.WHITE, line), 8)

        add(p, Ui.sub(this, "ⓘ " + getString(R.string.week_no_compare)), 16)

        if (me.isCaregiver()) {
            add(p, Ui.primary(this, getString(R.string.week_share_line)) { shareImage(st, elder) }, 16)
        }
        add(p, Ui.secondary(this, getString(R.string.week_history)) { history() }, 12)

        setScreen(top, p, NAV_WEEK, true)
    }

    private fun delta(d: Int, sp: Float): TextView {
        val s: String
        val color: Int
        if (d > 0) {
            s = "▲ $d"
            color = Ui.ACCENT
        } else if (d < 0) {
            s = "▼ " + (-d)
            color = Ui.PRIMARY
        } else {
            s = "＝"
            color = Ui.SUB
        }
        val t = Ui.text(this, s, sp, color, true)
        t.contentDescription = getString(R.string.week_vs_prev) + " " + s
        return t
    }

    private fun barRow(st: WeekStats, i: Int, max: Int): View {
        val type = CareTypes.MAIN[i]
        val row = Ui.hbox(this)
        row.minimumHeight = Ui.dp(this, 48)
        val lbl = Ui.text(this, CareTypes.emoji(type) + " " + CareTypes.label(this, type), 18, Ui.TEXT, false)
        lbl.maxLines = 1
        row.addView(lbl, Ui.lp(Ui.dp(this, 120), -2))
        val track = FrameLayout(this)
        val bar = View(this)
        bar.background = Ui.rounded(if (CareTypes.NIGHT == type) 0xFF3D5A80.toInt() else Ui.PRIMARY, Ui.dp(this, 6))
        track.addView(bar, FrameLayout.LayoutParams(0, Ui.dp(this, 22), Gravity.CENTER_VERTICAL))
        track.post {
            val lp = bar.layoutParams
            lp.width = if (st.totals[i] == 0) Ui.dp(this, 3) else Math.max(Ui.dp(this, 6), track.width * st.totals[i] / max)
            bar.layoutParams = lp
        }
        row.addView(track, LinearLayout.LayoutParams(0, Ui.dp(this, 28), 1f))
        val n = Ui.text(this, st.totals[i].toString(), 19, Ui.TEXT, true)
        n.gravity = Gravity.END
        row.addView(n, Ui.lp(Ui.dp(this, 44), -2))
        val d = delta(st.totals[i] - st.prevTotals[i], 18f)
        d.gravity = Gravity.END
        row.addView(d, Ui.lp(Ui.dp(this, 64), -2))
        row.setOnClickListener { daily(st, i) }
        row.contentDescription = CareTypes.label(this, type) + " " + st.totals[i]
        return row
    }

    private fun daily(st: WeekStats, i: Int) {
        val c = LineChartView(this)
        c.setData(st.daily[i], resources.getStringArray(R.array.weekdays_short), Ui.PRIMARY, true)
        c.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8))
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.week_daily_title, CareTypes.label(this, CareTypes.MAIN[i])))
            .setView(c)
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    private fun history() {
        val items = ArrayList<String>()
        val weeks = ArrayList<Long>()
        for (k in 1..8) {
            val w = DateUtil.addDays(thisWeek(), -7 * k)
            val total = db.count(w, DateUtil.addDays(w, 7))
            items.add(DateUtil.md(w) + " – " + DateUtil.md(DateUtil.addDays(w, 6)) + "　" + getString(R.string.week_hist_item, total))
            weeks.add(w)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.week_history)
            .setItems(items.toTypedArray()) { _, which ->
                week = weeks[which]
                render()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun shareImage(st: WeekStats, elder: String?) {
        Ui.confirm(this, getString(R.string.week_share_q)) {
            val lines = ArrayList<String>()
            lines.add(getString(R.string.week_card_total, st.total))
            for (i in CareTypes.MAIN.indices) {
                if (st.totals[i] > 0) {
                    lines.add(CareTypes.emoji(CareTypes.MAIN[i]) + " " + CareTypes.label(this, CareTypes.MAIN[i]) + "　" + st.totals[i])
                }
            }
            val nights = StringBuilder()
            val wk = resources.getStringArray(R.array.weekdays_short)
            for (i in 0 until 7) nights.append(wk[i]).append(" ").append(st.nights[i]).append("　")
            // 與 Java 的 String.trim() 相同：只去掉 ASCII 空白，保留結尾的全形空白
            lines.add("🌙 " + getString(R.string.week_nights) + "：" + nights.toString().trim { it <= ' ' })
            val title = getString(R.string.week_card_title, elder)
            val sub = DateUtil.ymd(st.weekStart) + " – " + DateUtil.md(DateUtil.addDays(st.weekStart, 6))
            ShareUtil.shareImage(
                this, ShareUtil.card(title, sub, lines, Ui.PRIMARY, getString(R.string.app_name)),
                st.summary(this, elder)
            )
        }
    }
}
