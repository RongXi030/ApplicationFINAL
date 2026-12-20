package com.example.applicationfinal.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import com.example.applicationfinal.R
import com.example.applicationfinal.data.Models
import com.example.applicationfinal.logic.SlotUtil
import com.example.applicationfinal.util.DateUtil
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** S09 照顧班表：週／月檢視；灰＝等待認領、綠＝已認領、淡色＝已完成（M04）。 */
class ScheduleActivity : BaseActivity() {

    companion object {
        internal fun slotColor(s: Models.Slot): Int = when (SlotUtil.status(s)) {
            SlotUtil.STATUS_DONE -> Ui.DONE_SLOT
            SlotUtil.STATUS_CLAIMED -> Ui.GREEN_SLOT
            else -> Ui.GRAY_SLOT
        }
    }

    private var month = false
    private var anchor = System.currentTimeMillis()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            month = savedInstanceState.getBoolean("month")
            anchor = savedInstanceState.getLong("anchor", anchor)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("month", month)
        outState.putLong("anchor", anchor)
    }

    override fun render() {
        db.extendSeries()
        val p = page()

        val toggle = MaterialButtonToggleGroup(this)
        toggle.isSingleSelection = true
        toggle.isSelectionRequired = true
        val wBtn = toggleBtn(getString(R.string.sched_week), 11)
        val mBtn = toggleBtn(getString(R.string.sched_month), 12)
        toggle.addView(wBtn, Ui.weight(1f))
        toggle.addView(mBtn, Ui.weight(1f))
        toggle.check(if (month) 12 else 11)
        toggle.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            month = id == 12
            render()
        }
        add(p, toggle, 4)

        val start: Long
        val end: Long
        val rangeLabel: String
        if (month) {
            val c = Calendar.getInstance()
            c.timeInMillis = DateUtil.dayStart(anchor)
            c.set(Calendar.DAY_OF_MONTH, 1)
            start = c.timeInMillis
            c.add(Calendar.MONTH, 1)
            end = DateUtil.addDays(c.timeInMillis, -1)
            rangeLabel = SimpleDateFormat("yyyy / M", Locale.US).format(Date(start))
        } else {
            start = DateUtil.weekStart(anchor)
            end = DateUtil.addDays(start, 6)
            rangeLabel = DateUtil.md(start) + " – " + DateUtil.md(end)
        }

        val nav = Ui.hbox(this)
        nav.addView(Ui.secondary(this, "‹") { shift(-1) }, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 56)))
        val range = Ui.h2(this, rangeLabel)
        range.gravity = Gravity.CENTER
        range.setOnClickListener {
            anchor = System.currentTimeMillis()
            render()
        }
        nav.addView(range, Ui.weight(1f))
        nav.addView(Ui.secondary(this, "›") { shift(1) }, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 56)))
        add(p, nav, 12)
        add(p, legend(), 8)

        val slots = db.slots(DateUtil.iso(start), DateUtil.iso(end))
        if (month) add(p, monthGrid(start, end, slots), 8)
        else weekList(p, start, slots)

        if (me.isCaregiver()) {
            add(p, Ui.sub(this, getString(R.string.sched_hint_cg)), 16)
            p.addView(Ui.gap(this, 80))
        } else {
            add(p, Ui.sub(this, getString(R.string.sched_hint_fam)), 16)
        }

        setScreen(topBar(getString(R.string.sched_title), false), p, NAV_SCHEDULE, true)

        if (me.isCaregiver()) {
            val fab = ExtendedFloatingActionButton(this)
            fab.text = getString(R.string.sched_need_help)
            fab.setTextSize(19f)
            fab.setIconResource(android.R.drawable.ic_input_add)
            fab.setBackgroundColor(Ui.ACCENT)
            fab.setTextColor(Ui.WHITE)
            fab.iconTint = ColorStateList.valueOf(Ui.WHITE)
            fab.setOnClickListener { startActivity(Intent(this, PublishSlotActivity::class.java)) }
            val lp = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.END
            )
            lp.setMargins(0, 0, Ui.dp(this, 16), Ui.dp(this, 88))
            root.addView(fab, lp)
        }
    }

    private fun toggleBtn(label: String, id: Int): MaterialButton {
        val b = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        b.id = id
        b.text = label
        b.setTextSize(18f)
        b.minHeight = Ui.dp(this, 52)
        b.isCheckable = true
        return b
    }

    private fun shift(dir: Int) {
        if (month) {
            val c = Calendar.getInstance()
            c.timeInMillis = anchor
            c.set(Calendar.DAY_OF_MONTH, 1)
            c.add(Calendar.MONTH, dir)
            anchor = c.timeInMillis
        } else {
            anchor = DateUtil.addDays(anchor, 7 * dir)
        }
        render()
    }

    private fun legend(): View {
        val l = Ui.hbox(this)
        // 三個圖例平分寬度，字太長（越南文）時自動換行
        l.addView(legendItem(Ui.GRAY_SLOT, getString(R.string.slot_pending)), Ui.weight(1f))
        l.addView(legendItem(Ui.GREEN_SLOT, getString(R.string.legend_claimed)), Ui.weight(1f))
        l.addView(legendItem(Ui.DONE_SLOT, getString(R.string.legend_done)), Ui.weight(1f))
        return l
    }

    private fun legendItem(color: Int, label: String): View {
        val i = Ui.hbox(this)
        val box = View(this)
        box.background = Ui.rounded(color, Ui.dp(this, 4))
        i.addView(box, Ui.lp(Ui.dp(this, 18), Ui.dp(this, 18)))
        i.gravity = Gravity.CENTER_VERTICAL
        val t = Ui.text(this, label, 18, Ui.SUB, false)
        t.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 4), 0)
        i.addView(t, Ui.weight(1f))
        return i
    }

    private fun weekList(p: LinearLayout, start: Long, slots: List<Models.Slot>) {
        val wk = resources.getStringArray(R.array.weekdays)
        val todayIso = DateUtil.iso(System.currentTimeMillis())
        for (i in 0 until 7) {
            val d = DateUtil.addDays(start, i)
            val iso = DateUtil.iso(d)
            val day = Ui.vbox(this)
            day.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10))
            day.background = Ui.rounded(Ui.WHITE, Ui.dp(this, 14))
            val h = Ui.text(
                this, wk[i] + "  " + DateUtil.md(d) + (if (iso == todayIso) "（" + getString(R.string.today) + "）" else ""),
                18, if (iso == todayIso) Ui.PRIMARY else Ui.TEXT, true
            )
            day.addView(h)
            var any = false
            for (s in slots) {
                if (s.date != iso) continue
                any = true
                day.addView(slotChip(s), Ui.withMargins(Ui.matchWrap(), this, 0, 6, 0, 0))
            }
            if (!any) day.addView(Ui.text(this, "—", 18, Ui.LINE, false))
            add(p, day, 8)
        }
    }

    private fun slotChip(s: Models.Slot): View {
        val chip = Ui.hbox(this)
        chip.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10))
        chip.background = Ui.rounded(slotColor(s), Ui.dp(this, 12))
        chip.minimumHeight = Ui.dp(this, 52)
        chip.addView(Ui.text(this, SlotUtil.period(this, s.period) + (if (s.series > 0) " 🔁" else ""), 18, Ui.TEXT, true), Ui.weight(1f))
        chip.addView(Ui.text(this, SlotUtil.statusText(this, db, s), 18, Ui.SUB, false))
        chip.setOnClickListener { openSlot(s.id) }
        return chip
    }

    private fun monthGrid(start: Long, end: Long, slots: List<Models.Slot>): View {
        val g = GridLayout(this)
        g.columnCount = 7
        val wk = resources.getStringArray(R.array.weekdays_short)
        for (w in wk) {
            val t = Ui.text(this, w, 18, Ui.SUB, true)
            t.gravity = Gravity.CENTER
            g.addView(t, cellLp())
        }
        val lead = DateUtil.dayIndexInWeek(start)
        for (i in 0 until lead) g.addView(View(this), cellLp())
        val todayIso = DateUtil.iso(System.currentTimeMillis())
        var d = start
        while (d <= end) {
            val iso = DateUtil.iso(d)
            val cell = Ui.vbox(this)
            cell.gravity = Gravity.CENTER_HORIZONTAL
            cell.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4))
            cell.minimumHeight = Ui.dp(this, 64)
            cell.background = Ui.rounded(if (iso == todayIso) Ui.PRIMARY_LIGHT else Ui.WHITE, Ui.dp(this, 10))
            val num = Ui.text(this, DateUtil.md(d).split("/")[1], 18, Ui.TEXT, iso == todayIso)
            num.gravity = Gravity.CENTER
            cell.addView(num)
            val daySlots = ArrayList<Models.Slot>()
            for (s in slots) {
                if (s.date != iso) continue
                daySlots.add(s)
                val bar = View(this)
                bar.background = Ui.rounded(if (s.isClaimed()) 0xFF4CAF7A.toInt() else 0xFF9E9E9E.toInt(), Ui.dp(this, 3))
                cell.addView(bar, Ui.withMargins(Ui.lp(Ui.dp(this, 30), Ui.dp(this, 6)), this, 0, 3, 0, 0))
            }
            if (daySlots.isNotEmpty()) {
                cell.setOnClickListener {
                    if (daySlots.size == 1) {
                        openSlot(daySlots[0].id)
                        return@setOnClickListener
                    }
                    val names = Array(daySlots.size) { k ->
                        val s = daySlots[k]
                        SlotUtil.period(this, s.period) + "　" + SlotUtil.statusText(this, db, s)
                    }
                    MaterialAlertDialogBuilder(this).setTitle(DateUtil.ymd(DateUtil.parseIso(iso)))
                        .setItems(names) { _, which -> openSlot(daySlots[which].id) }.show()
                }
            }
            g.addView(cell, cellLp())
            d = DateUtil.addDays(d, 1)
        }
        return g
    }

    private fun cellLp(): GridLayout.LayoutParams {
        val lp = GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f))
        lp.width = 0
        lp.setMargins(Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2))
        return lp
    }

    private fun openSlot(id: Long) {
        startActivity(Intent(this, SlotDetailActivity::class.java).putExtra("slot", id))
    }
}
