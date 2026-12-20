package com.example.applicationfinal.ui

import android.app.TimePickerDialog
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import com.example.applicationfinal.R
import com.example.applicationfinal.data.CareTypes
import com.example.applicationfinal.logic.Routine
import com.example.applicationfinal.util.DateUtil
import com.google.android.material.checkbox.MaterialCheckBox

/**
 * S16 設定 › 每日例行設定（FR-01-11）：哪些項目、在哪些時段要做，全部用勾選，不需打字。
 * 設定存在群組資料（雲端），換手機或家人接手時都能沿用。只有照顧者能修改。
 */
class RoutineActivity : BaseActivity() {

    companion object {
        private fun scroller(v: View): ScrollView? {
            if (v is ScrollView) return v
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    val s = scroller(v.getChildAt(i))
                    if (s != null) return s
                }
            }
            return null
        }
    }

    private lateinit var r: Routine

    override fun render() {
        if (!me.isCaregiver()) {
            finish()
            return
        }
        r = Routine.parse(db.routineJson())
        val slotNames = resources.getStringArray(R.array.routine_slots)
        val p = page()

        // 定時項目與各自的時段
        add(p, Ui.h2(this, getString(R.string.routine_items)), 8)
        add(p, Ui.sub(this, getString(R.string.routine_items_hint)), 2)
        for (item in Routine.CANDIDATES) {
            val box = Ui.vbox(this)
            val on = check(CareTypes.emoji(item) + " " + CareTypes.label(this, item), r.has(item), 20f, true)
            on.setOnCheckedChangeListener { _, v ->
                r.setItem(item, v)
                save()
            }
            box.addView(on)
            if (r.has(item)) {
                // 每項一排勾選框：早上、中午、晚上、睡前（字大時兩兩一列）
                var row: LinearLayout? = null
                for (s in 0 until Routine.SLOTS) {
                    if (s % 2 == 0) {
                        row = Ui.hbox(this)
                        box.addView(row, Ui.matchWrap())
                    }
                    val slot = s
                    val cb = check(slotNames[s], r.needs(item, s), 18f, false)
                    cb.setOnCheckedChangeListener { _, v ->
                        r.setSlot(item, slot, v)
                        save()
                    }
                    row!!.addView(cb, Ui.weight(1f))
                }
                box.setPadding(0, 0, 0, Ui.dp(this, 6))
            }
            add(p, Ui.cardWith(this, Ui.WHITE, box), 10)
        }

        // 時段時間範圍
        add(p, Ui.h2(this, getString(R.string.routine_ranges)), 24)
        for (s in 0 until Routine.SLOTS) {
            val slot = s
            val row = Ui.hbox(this)
            row.addView(Ui.text(this, slotNames[s], 19, Ui.TEXT, true), Ui.lp(Ui.dp(this, 96), -2))
            row.addView(Ui.secondary(this, DateUtil.hm(r.ranges[s][0])) { pickTime(slot, 0) }, Ui.weight(1f))
            row.addView(Ui.body(this, " – "))
            row.addView(Ui.secondary(this, DateUtil.hm(r.ranges[s][1])) { pickTime(slot, 1) }, Ui.weight(1f))
            add(p, row, 8)
        }

        // 換尿布、翻身提醒間隔
        add(p, Ui.h2(this, getString(R.string.routine_interval)), 24)
        add(p, Ui.sub(this, getString(R.string.routine_interval_hint)), 2)
        for (t in Routine.TIMERS) {
            val cur = r.interval[t]!!
            add(p, Ui.text(this, CareTypes.emoji(t) + " " + CareTypes.label(this, t), 19, Ui.TEXT, true), 12)
            val row = Ui.hbox(this)
            row.gravity = Gravity.CENTER
            row.addView(Ui.secondary(this, "－") {
                r.interval[t] = Math.max(0, cur - 1)
                save()
            }, Ui.lp(Ui.dp(this, 72), Ui.dp(this, 56)))
            val v = Ui.text(this, if (cur == 0) getString(R.string.routine_off) else getString(R.string.routine_hours, cur), 22, Ui.TEXT, true)
            v.gravity = Gravity.CENTER
            row.addView(v, Ui.weight(1f))
            row.addView(Ui.secondary(this, "＋") {
                r.interval[t] = Math.min(12, cur + 1)
                save()
            }, Ui.lp(Ui.dp(this, 72), Ui.dp(this, 56)))
            add(p, row, 4)
        }
        add(p, Ui.sub(this, "☁️ " + getString(R.string.routine_cloud_note)), 20)

        setScreen(topBar(getString(R.string.routine_title), true), p, null, true)
    }

    private fun check(label: String, on: Boolean, sp: Float, bold: Boolean): MaterialCheckBox {
        val c = MaterialCheckBox(this)
        c.text = label
        c.setTextSize(sp)
        c.isChecked = on
        c.minHeight = Ui.dp(this, 52)
        if (bold) c.typeface = Typeface.DEFAULT_BOLD
        return c
    }

    /** 用滾輪調整時段的開始（which=0）或結束（which=1）。 */
    private fun pickTime(slot: Int, which: Int) {
        val cur = r.ranges[slot][which]
        TimePickerDialog(this, android.R.style.Theme_Holo_Light_Dialog_NoActionBar, { _, h, m ->
            val v = h * 60 + m
            val start = if (which == 0) v else r.ranges[slot][0]
            val end = if (which == 1) v else r.ranges[slot][1]
            if (end <= start) {
                Toast.makeText(this, R.string.routine_bad_range, Toast.LENGTH_SHORT).show()
            } else {
                r.ranges[slot][which] = v
                save()
            }
        }, cur / 60, cur % 60, true).show()
    }

    private fun save() {
        db.setRoutine(r.toJson())
        // 勾選框的監聽器還在執行中，延後一點再重畫；重畫後回到原本捲動的位置
        root.post {
            val before = scroller(root)
            val y = before?.scrollY ?: 0
            render()
            val after = scroller(root)
            after?.post { after.scrollTo(0, y) }
        }
    }
}
