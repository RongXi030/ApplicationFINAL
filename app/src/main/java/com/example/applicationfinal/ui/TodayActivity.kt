package com.example.applicationfinal.ui

import android.app.TimePickerDialog
import android.media.MediaPlayer
import android.view.Gravity
import android.widget.PopupMenu
import android.widget.Toast
import com.example.applicationfinal.R
import com.example.applicationfinal.data.CareTypes
import com.example.applicationfinal.data.Models
import com.example.applicationfinal.util.DateUtil
import com.google.android.material.button.MaterialButton
import java.util.Calendar

/** S06 今日紀錄（時間軸）。當日的紀錄可改時間或刪除（FR-01-9）。只有照顧者能進入。 */
class TodayActivity : BaseActivity() {

    private var day = DateUtil.dayStart(System.currentTimeMillis())
    private var player: MediaPlayer? = null

    override fun render() {
        if (!me.isCaregiver()) {
            finish()
            return
        }
        val p = page()
        val dateRow = Ui.hbox(this)
        val prev = Ui.secondary(this, "‹") {
            day = DateUtil.addDays(day, -1)
            render()
        }
        prev.contentDescription = getString(R.string.prev_day)
        dateRow.addView(prev, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 56)))
        val wk = resources.getStringArray(R.array.weekdays)
        val isToday = day == DateUtil.dayStart(System.currentTimeMillis())
        val date = Ui.h2(
            this,
            DateUtil.ymd(day) + " " + wk[DateUtil.dayIndexInWeek(day)] + (if (isToday) "（" + getString(R.string.today) + "）" else "")
        )
        date.gravity = Gravity.CENTER
        dateRow.addView(date, Ui.weight(1f))
        val next = Ui.secondary(this, "›") {
            day = DateUtil.addDays(day, 1)
            render()
        }
        next.contentDescription = getString(R.string.next_day)
        next.isEnabled = !isToday
        dateRow.addView(next, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 56)))
        add(p, dateRow, 4)

        val list = db.records(day, DateUtil.addDays(day, 1))
        add(p, Ui.sub(this, getString(R.string.today_total, list.size)), 12)
        if (list.isEmpty()) add(p, Ui.body(this, getString(R.string.today_empty)), 24)

        val editable = isToday
        for (i in list.size - 1 downTo 0) {
            val r = list[i]
            val row = Ui.hbox(this)
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10))
            row.background = Ui.rounded(Ui.WHITE, Ui.dp(this, 14))
            row.addView(Ui.text(this, DateUtil.hm(r.ts), 20, Ui.PRIMARY, true), Ui.lp(Ui.dp(this, 72), -2))
            row.addView(Ui.text(this, CareTypes.recordEmoji(r) + "  " + CareTypes.recordLabel(this, r), 20, Ui.TEXT, false), Ui.weight(1f))
            if (r.memoPath != null) row.addView(Ui.speaker(this) { play(r.memoPath!!) })
            if (editable) {
                val more = Ui.flat(this, "⋯", null)
                more.setTextSize(24f)
                more.contentDescription = getString(R.string.today_more)
                more.setOnClickListener { menu(more, r) }
                row.addView(more, Ui.lp(Ui.dp(this, 56), Ui.dp(this, 56)))
            }
            add(p, row, 8)
        }
        if (!editable && list.isNotEmpty()) add(p, Ui.sub(this, getString(R.string.today_readonly)), 12)
        setScreen(topBar(getString(R.string.today_title), true), p, null, true)
    }

    private fun menu(anchor: MaterialButton, r: Models.CareRecord) {
        val m = PopupMenu(this, anchor)
        m.menu.add(0, 1, 0, R.string.today_change_time)
        m.menu.add(0, 2, 1, R.string.delete)
        m.setOnMenuItemClickListener { item ->
            if (item.itemId == 1) changeTime(r)
            else Ui.confirm(this, getString(R.string.today_delete_q, CareTypes.recordLabel(this, r), DateUtil.hm(r.ts))) {
                db.deleteRecord(r.id)
                render()
            }
            true
        }
        m.show()
    }

    /** 用滾輪選時間（Holo 樣式的 TimePicker 為滾輪）。 */
    private fun changeTime(r: Models.CareRecord) {
        val c = Calendar.getInstance()
        c.timeInMillis = r.ts
        val d = TimePickerDialog(this, android.R.style.Theme_Holo_Light_Dialog_NoActionBar, { _, h, min ->
            val n = Calendar.getInstance()
            n.timeInMillis = r.ts
            n.set(Calendar.HOUR_OF_DAY, h)
            n.set(Calendar.MINUTE, min)
            if (n.timeInMillis > System.currentTimeMillis()) {
                Toast.makeText(this, R.string.today_future, Toast.LENGTH_SHORT).show()
            } else {
                db.updateRecordTime(r.id, n.timeInMillis)
                render()
            }
        }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true)
        d.show()
    }

    private fun play(path: String) {
        stopPlayer()
        try {
            val mp = MediaPlayer()
            player = mp
            mp.setDataSource(path)
            mp.prepare()
            mp.start()
        } catch (e: Exception) {
            Toast.makeText(this, R.string.memo_play_fail, Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopPlayer() {
        player?.release()
        player = null
    }

    override fun onPause() {
        super.onPause()
        stopPlayer()
    }
}
