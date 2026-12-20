package com.example.applicationfinal.ui

import android.text.TextUtils
import android.view.Gravity
import android.widget.GridLayout
import android.widget.Toast
import com.example.applicationfinal.R
import com.example.applicationfinal.data.Prefs
import com.example.applicationfinal.logic.SlotUtil
import com.example.applicationfinal.notify.Notifier
import com.example.applicationfinal.util.DateUtil
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.TreeSet

/** S10 發布「需要人手」：用選的，不需打字（FR-04-5）。 */
class PublishSlotActivity : BaseActivity() {

    private val dates = TreeSet<String>()
    private var period = SlotUtil.FULL
    private var repeat = false
    private var withNotes = false
    private var built = false

    override fun render() {
        if (!me.isCaregiver()) {
            finish()
            return
        }
        if (built) return
        built = true
        val p = page()

        add(p, Ui.h2(this, getString(R.string.pub_dates)), 4)
        add(p, Ui.sub(this, getString(R.string.pub_dates_hint)), 2)
        val g = GridLayout(this)
        g.columnCount = 7
        val wk = resources.getStringArray(R.array.weekdays_short)
        for (w in wk) {
            val t = Ui.text(this, w, 18, Ui.SUB, true)
            t.gravity = Gravity.CENTER
            g.addView(t, cellLp())
        }
        val today = DateUtil.dayStart(System.currentTimeMillis())
        val first = DateUtil.weekStart(today)
        // 7 欄放不下 18sp 的「月/日」，格子只寫日，月份範圍寫在上方
        add(p, Ui.body(this, DateUtil.md(first) + " – " + DateUtil.md(DateUtil.addDays(first, 34))), 6)
        for (i in 0 until 35) {
            val d = DateUtil.addDays(first, i)
            val iso = DateUtil.iso(d)
            val past = d < today
            val md = DateUtil.md(d)
            val day = md.substring(md.indexOf('/') + 1)
            // 每月 1 日標出月份，跨月時看得出來
            val cell = Ui.text(this, if ("1" == day) md else day, 18, if (past) Ui.LINE else Ui.TEXT, false)
            cell.maxLines = 1
            cell.contentDescription = md
            cell.gravity = Gravity.CENTER
            cell.minHeight = Ui.dp(this, 52)
            cell.background = Ui.rounded(Ui.WHITE, Ui.dp(this, 10))
            if (!past) {
                cell.setOnClickListener {
                    if (dates.contains(iso)) {
                        dates.remove(iso)
                        cell.background = Ui.rounded(Ui.WHITE, Ui.dp(this, 10))
                        cell.setTextColor(Ui.TEXT)
                    } else {
                        dates.add(iso)
                        cell.background = Ui.rounded(Ui.PRIMARY, Ui.dp(this, 10))
                        cell.setTextColor(Ui.WHITE)
                    }
                }
            }
            g.addView(cell, cellLp())
        }
        add(p, g, 8)

        add(p, Ui.h2(this, getString(R.string.pub_period)), 20)
        val tg = MaterialButtonToggleGroup(this)
        tg.isSingleSelection = true
        tg.isSelectionRequired = true
        for (i in 0 until 4) {
            val b = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
            b.id = 100 + i
            b.text = SlotUtil.period(this, i)
            b.setTextSize(18f)
            b.minHeight = Ui.dp(this, 56)
            b.isCheckable = true
            b.setPadding(0, 0, 0, 0)
            tg.addView(b, Ui.weight(1f))
        }
        tg.check(100 + period)
        tg.addOnButtonCheckedListener { _, id, checked -> if (checked) period = id - 100 }
        add(p, tg, 8)
        add(p, Ui.sub(this, getString(R.string.pub_period_hint)), 4)

        val rep = sw(getString(R.string.pub_repeat), false)
        rep.setOnCheckedChangeListener { _, on -> repeat = on }
        add(p, rep, 20)
        add(p, Ui.sub(this, getString(R.string.pub_repeat_hint)), 0)
        val notes = sw(getString(R.string.pub_with_notes), false)
        notes.setOnCheckedChangeListener { _, on -> withNotes = on }
        add(p, notes, 12)

        add(p, Ui.primary(this, getString(R.string.pub_publish)) { publish() }, 24)
        setScreen(topBar(getString(R.string.pub_title), true), p, null, true)
    }

    private fun sw(label: String, on: Boolean): MaterialSwitch {
        val s = MaterialSwitch(this)
        s.text = label
        s.setTextSize(19f)
        s.isChecked = on
        s.minHeight = Ui.dp(this, 56)
        return s
    }

    private fun cellLp(): GridLayout.LayoutParams {
        val lp = GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f))
        lp.width = 0
        lp.setMargins(Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2))
        return lp
    }

    private fun publish() {
        if (dates.isEmpty()) {
            Toast.makeText(this, R.string.pub_need_date, Toast.LENGTH_SHORT).show()
            return
        }
        val titles = ArrayList<String>()
        for (d in dates) titles.add(d.substring(5).replace('-', '/') + " " + SlotUtil.period(this, period))
        Ui.confirm(this, getString(R.string.pub_confirm, TextUtils.join("、", titles))) {
            val created = ArrayList<String>()
            for (d in dates) {
                if (db.slotExists(d, period)) continue
                val id = db.addSlot(d, period, 0, withNotes)
                if (repeat) db.setSeries(id, id)
                created.add(d)
            }
            if (repeat) db.extendSeries()
            if (created.isEmpty()) {
                Toast.makeText(this, R.string.pub_exists, Toast.LENGTH_SHORT).show()
                return@confirm
            }
            val fPeriod = period
            Notifier.toFamily(this, Prefs.N_SCHEDULE) { lc ->
                val t = ArrayList<String>()
                val wk = lc.resources.getStringArray(R.array.weekdays)
                for (d in created) {
                    val ms = DateUtil.parseIso(d)
                    t.add(wk[DateUtil.dayIndexInWeek(ms)] + " " + DateUtil.md(ms))
                }
                lc.getString(R.string.notif_need_help, TextUtils.join("、", t), SlotUtil.period(lc, fPeriod))
            }
            Toast.makeText(this, R.string.pub_done, Toast.LENGTH_LONG).show()
            finish()
        }
    }
}
