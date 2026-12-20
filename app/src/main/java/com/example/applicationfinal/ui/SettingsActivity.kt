package com.example.applicationfinal.ui

import android.app.TimePickerDialog
import android.content.Intent
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.applicationfinal.R
import com.example.applicationfinal.data.CareTypes
import com.example.applicationfinal.data.Prefs
import com.example.applicationfinal.logic.Fatigue
import com.example.applicationfinal.notify.Alarms
import com.example.applicationfinal.sync.Sync
import com.example.applicationfinal.util.DateUtil
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import java.io.File
import java.util.Random

/** S16 設定（M13）。 */
class SettingsActivity : BaseActivity() {

    override fun render() {
        val p = page()
        val cg = me.isCaregiver()

        add(
            p, Ui.sub(
                this, getString(
                    R.string.set_me, me.nickname,
                    if (cg) getString(R.string.role_caregiver) else getString(R.string.role_family_short)
                )
            ), 4
        )
        val sync = Sync.get(this)
        add(
            p, Ui.text(
                this,
                if (sync.connected()) "☁️ " + getString(R.string.sync_on)
                else if (sync.enabled()) "⏳ " + getString(R.string.sync_pending) else "📱 " + getString(R.string.sync_off),
                17, if (sync.connected()) Ui.PRIMARY else Ui.SUB, true
            ), 4
        )

        // 語言
        section(p, "🌐 " + getString(R.string.language))
        add(p, toggle(arrayOf("中文", "Tiếng Việt"), if ("vi" == lang()) 1 else 0) { i ->
            db.setUserLang(me.id, if (i == 1) "vi" else "zh")
            restartApp()
        }, 6)

        // 字體大小
        section(p, "🔠 " + getString(R.string.set_font))
        add(p, toggle(resources.getStringArray(R.array.font_sizes), Prefs.font(this)) { i ->
            Prefs.setFont(this, i)
            restartApp()
        }, 6)

        if (cg) {
            // 夜間模式時段
            section(p, "🌙 " + getString(R.string.set_night))
            val nr = Ui.hbox(this)
            nr.addView(Ui.secondary(this, DateUtil.hm(Prefs.nightStart(this))) { pickTime(true) }, Ui.weight(1f))
            val dash = Ui.body(this, "  –  ")
            nr.addView(dash)
            nr.addView(Ui.secondary(this, DateUtil.hm(Prefs.nightEnd(this))) { pickTime(false) }, Ui.weight(1f))
            add(p, nr, 6)

            // 每日例行設定（首頁進度格與計時卡）
            section(p, "🗓️ " + getString(R.string.routine_title))
            add(p, Ui.sub(this, getString(R.string.routine_entry_hint)), 2)
            add(p, Ui.secondary(this, getString(R.string.routine_title) + " ›") {
                startActivity(Intent(this, RoutineActivity::class.java))
            }, 6)

            // 各項目單日上限：選項目後用加減按鈕設定（FR-05-2）
            section(p, "🔒 " + getString(R.string.set_limit))
            add(p, Ui.sub(this, getString(R.string.set_limit_hint)), 2)
            add(p, Ui.secondary(this, CareTypes.emoji(limitItem) + " " + CareTypes.label(this, limitItem) + "  ▾") { pickLimitItem() }, 6)
            val lr = Ui.hbox(this)
            lr.gravity = Gravity.CENTER
            val cur = Prefs.itemLimit(this, limitItem)
            lr.addView(Ui.secondary(this, "－") {
                Prefs.setItemLimit(this, limitItem, Math.max(0, cur - 1))
                render()
            }, Ui.lp(Ui.dp(this, 72), Ui.dp(this, 56)))
            val lim = Ui.text(
                this, if (cur == 0) getString(R.string.set_limit_off) else getString(R.string.set_limit_value, cur),
                22, Ui.TEXT, true
            )
            lim.gravity = Gravity.CENTER
            lr.addView(lim, Ui.weight(1f))
            lr.addView(Ui.secondary(this, "＋") {
                Prefs.setItemLimit(this, limitItem, Math.min(99, cur + 1))
                render()
            }, Ui.lp(Ui.dp(this, 72), Ui.dp(this, 56)))
            add(p, lr, 6)

            val fat = sw("🔒 " + getString(R.string.set_fatigue), Prefs.fatigueOn(this))
            fat.setOnCheckedChangeListener { _, on -> Prefs.setFatigueOn(this, on) }
            add(p, fat, 12)

            // 私人區上鎖
            val lock = sw("🔒 " + getString(R.string.set_lock), Prefs.lockOn(this))
            lock.setOnCheckedChangeListener { b, on ->
                if (on) {
                    b.isChecked = false
                    PrivateLock.setupPin(this) { render() }
                } else {
                    b.isChecked = true
                    PrivateLock.prompt(this) {
                        Prefs.setLock(this, false, "")
                        Prefs.setBio(this, false)
                        render()
                    }
                }
            }
            add(p, lock, 4)
            if (Prefs.lockOn(this)) {
                val bio = sw("👆 " + getString(R.string.set_bio), Prefs.bioOn(this))
                bio.setOnCheckedChangeListener { _, on -> Prefs.setBio(this, on) }
                add(p, bio, 4)
            }

            // 長輩稱呼
            section(p, "👵 " + getString(R.string.set_elder))
            add(p, Ui.secondary(this, db.group()!!.elder + "　✏️") { editElder() }, 6)

            add(p, Ui.secondary(this, "📒 " + getString(R.string.notes_title)) {
                startActivity(Intent(this, HandoverActivity::class.java))
            }, 12)
            add(p, Ui.secondary(this, "👥 " + getString(R.string.group_title)) {
                startActivity(Intent(this, GroupActivity::class.java))
            }, 8)
        }

        // 通知
        section(p, "🔔 " + getString(R.string.set_notif))
        add(p, notifSwitch(getString(R.string.set_notif_weekly), Prefs.N_WEEKLY), 4)
        if (cg) add(p, notifSwitch(getString(R.string.set_notif_claim), Prefs.N_CLAIM), 4)
        add(p, notifSwitch(getString(R.string.set_notif_schedule), Prefs.N_SCHEDULE), 4)

        // 示範用：切換使用者
        if (!sync.connected() || cg) section(p, "🧪 " + getString(R.string.demo_title))
        if (!sync.connected()) {
            // 單機示範版才能切換身分；雲端模式每個人用自己的手機
            add(p, Ui.sub(this, getString(R.string.demo_note)), 2)
            add(p, Ui.secondary(this, getString(R.string.demo_switch)) { switchUser() }, 6)
        }
        if (cg) add(p, Ui.secondary(this, getString(R.string.demo_sample)) { sampleData() }, 8)

        add(p, Ui.divider(this), 24)
        val leave: TextView = Ui.flat(this, getString(if (cg) R.string.set_leave_cg else R.string.set_leave_fam)) { leave() }
        leave.setTextColor(Ui.DANGER)
        add(p, leave, 12)
        add(p, Ui.sub(this, getString(R.string.set_version)), 12)

        setScreen(topBar(getString(R.string.nav_settings), false), p, NAV_SETTINGS, true)
    }

    private var limitItem = CareTypes.DIAPER

    private fun pickLimitItem() {
        val items = Fatigue.LIMIT_ITEMS
        val names = Array(items.size) { i ->
            val v = Prefs.itemLimit(this, items[i])
            CareTypes.emoji(items[i]) + " " + CareTypes.label(this, items[i]) + "（" +
                (if (v == 0) getString(R.string.set_limit_off) else getString(R.string.set_limit_value, v)) + "）"
        }
        MaterialAlertDialogBuilder(this).setTitle(R.string.set_limit)
            .setItems(names) { _, which ->
                limitItem = items[which]
                render()
            }
            .setNegativeButton(R.string.cancel, null).show()
    }

    private fun section(p: LinearLayout, title: String) {
        add(p, Ui.h2(this, title), 22)
    }

    internal fun interface IntCb {
        fun on(i: Int)
    }

    private fun toggle(labels: Array<String>, checked: Int, cb: IntCb): View {
        val tg = MaterialButtonToggleGroup(this)
        tg.isSingleSelection = true
        tg.isSelectionRequired = true
        for (i in labels.indices) {
            val b = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
            b.id = 300 + i
            b.text = labels[i]
            b.setTextSize(18f)
            b.minHeight = Ui.dp(this, 56)
            b.isCheckable = true
            b.setPadding(0, 0, 0, 0)
            tg.addView(b, Ui.weight(1f))
        }
        tg.check(300 + checked)
        tg.addOnButtonCheckedListener { _, id, on ->
            if (on && id - 300 != checked) cb.on(id - 300)
        }
        return tg
    }

    private fun sw(label: String, on: Boolean): MaterialSwitch {
        val s = MaterialSwitch(this)
        s.text = label
        s.setTextSize(19f)
        s.isChecked = on
        s.minHeight = Ui.dp(this, 56)
        return s
    }

    private fun notifSwitch(label: String, kind: String): View {
        val s = sw(label, Prefs.notif(this, me.id, kind))
        s.setOnCheckedChangeListener { _, on -> Prefs.setNotif(this, me.id, kind, on) }
        return s
    }

    private fun pickTime(start: Boolean) {
        val cur = if (start) Prefs.nightStart(this) else Prefs.nightEnd(this)
        TimePickerDialog(this, android.R.style.Theme_Holo_Light_Dialog_NoActionBar, { _, h, m ->
            val v = h * 60 + m
            if (start) Prefs.setNight(this, v, Prefs.nightEnd(this))
            else Prefs.setNight(this, Prefs.nightStart(this), v)
            render()
        }, cur / 60, cur % 60, true).show()
    }

    private fun editElder() {
        val np = NamePicker(this, resources.getStringArray(R.array.elder_names), getString(R.string.role_custom_hint), -1)
        np.setValue(db.group()!!.elder)
        np.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0)
        MaterialAlertDialogBuilder(this).setTitle(R.string.set_elder).setView(np)
            .setPositiveButton(R.string.save) { _, _ ->
                val v = np.value()
                if (v.isNotEmpty()) db.setElder(v)
                render()
            }
            .setNegativeButton(R.string.cancel, null).show()
    }

    /** 示範版：所有成員在同一支手機，可切換身分看看家人端畫面。 */
    private fun switchUser() {
        val users = db.users()
        val names = Array(users.size + 1) { i ->
            if (i < users.size) {
                val u = users[i]
                (if (u.isCaregiver()) "🧡 " else "👤 ") + u.nickname +
                    (if (u.id == me.id) "（" + getString(R.string.demo_current) + "）" else "")
            } else {
                "➕ " + getString(R.string.demo_join)
            }
        }
        MaterialAlertDialogBuilder(this).setTitle(R.string.demo_switch)
            .setItems(names) { _, which ->
                if (which == users.size) {
                    startActivity(Intent(this, RoleActivity::class.java))
                    return@setItems
                }
                PrivateLock.lockNow()
                Prefs.setCurrentUser(this, users[which].id)
                Sync.get(this).listenNotifs()
                restartApp()
            }
            .setNegativeButton(R.string.cancel, null).show()
    }

    /** 示範版：產生過去兩週的範例紀錄，方便展示週報與疲勞提醒。 */
    private fun sampleData() {
        Ui.confirm(this, getString(R.string.demo_sample_q)) {
            val r = Random(7)
            val today = DateUtil.dayStart(System.currentTimeMillis())
            for (day in 14 downTo 1) {
                val d = DateUtil.addDays(today, -day)
                val plan = arrayOf(intArrayOf(7, 0), intArrayOf(12, 0), intArrayOf(18, 0)) // 三餐時段
                for (pl in plan) {
                    db.addRecord("feed", null, d + (pl[0] * 60 + r.nextInt(30)) * 60_000L, me.id, null)
                    db.addRecord("med", null, d + (pl[0] * 60 + 30 + r.nextInt(20)) * 60_000L, me.id, null)
                }
                // 迴圈條件每圈都重新抽亂數（與原本 Java 的 for 迴圈相同），產生的範例資料才會一樣
                var k = 0
                while (k < 5 + r.nextInt(3)) {
                    db.addRecord("diaper", null, d + (6 + k * 3) * DateUtil.HOUR + r.nextInt(50) * 60_000L, me.id, null)
                    k++
                }
                k = 0
                while (k < 4 + r.nextInt(3)) {
                    db.addRecord("turn", null, d + (8 + k * 3) * DateUtil.HOUR + r.nextInt(50) * 60_000L, me.id, null)
                    k++
                }
                if (day % 2 == 0) db.addRecord("bath", null, d + 20 * DateUtil.HOUR, me.id, null)
                if (day == 9) db.addRecord("clinic", null, d + 10 * DateUtil.HOUR, me.id, null)
                if (day % 3 == 0) db.addRecord("other", "rehab", d + 15 * DateUtil.HOUR, me.id, null)
                // 半夜起來：最近 8 晚每晚 2–3 次
                val nights = if (day <= 8) 2 + r.nextInt(2) else r.nextInt(2)
                for (n in 0 until nights) {
                    db.addRecord("night", null, DateUtil.addDays(d, 1) + (1 + n) * DateUtil.HOUR + r.nextInt(40) * 60_000L, me.id, null)
                }
            }
            Prefs.setDismissedUntil(this, "night", 0)
            Toast.makeText(this, R.string.demo_sample_done, Toast.LENGTH_SHORT).show()
        }
    }

    private fun leave() {
        if (me.isCaregiver()) {
            Ui.confirm(this, getString(R.string.set_leave_cg_q)) {
                Sync.get(this).deleteGroup {
                    val l = lang()
                    db.wipeLocal()
                    Prefs.clearAll(this)
                    Prefs.setLang(this, 0, l)
                    deleteDir(File(filesDir, "memos"))
                    Alarms.scheduleWeekly(this)
                    restartApp()
                }
            }
        } else {
            Ui.confirm(this, getString(R.string.set_leave_fam_q)) {
                if (Sync.get(this).connected()) {
                    // 雲端：放掉認領、刪除自己的成員資料，這支手機回到開始畫面
                    for (s in db.slotsFrom(DateUtil.iso(System.currentTimeMillis()))) {
                        if (s.claimerId == me.id) db.claimSlot(s.id, 0)
                    }
                    Sync.get(this).leave(me.id)
                    val l = lang()
                    db.wipeLocal()
                    Prefs.clearAll(this)
                    Prefs.setLang(this, 0, l)
                    restartApp()
                    return@confirm
                }
                db.removeUser(me.id)
                // 示範版：家人離開後回到照顧者身分
                Prefs.setCurrentUser(this, db.group()!!.caregiverId)
                restartApp()
            }
        }
    }

    private fun deleteDir(f: File) {
        val kids = f.listFiles()
        if (kids != null) for (k in kids) deleteDir(k)
        f.delete()
    }
}
