package com.example.applicationfinal.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.applicationfinal.R
import com.example.applicationfinal.data.CareTypes
import com.example.applicationfinal.data.Prefs
import com.example.applicationfinal.logic.Fatigue
import com.example.applicationfinal.logic.Routine
import com.example.applicationfinal.notify.Notifier
import com.example.applicationfinal.util.DateUtil
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.card.MaterialCardView
import java.io.File
import java.util.Calendar

/** S03 照顧者首頁（一鍵紀錄）／S04 夜間模式／S05 其他選單／S13 疲勞提醒卡。 */
class HomeActivity : BaseActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastNight = false
    private var showMore = false

    // 撤銷提示條
    private var undoId: Long = 0
    private var undoText: String? = null
    private var undoLeft = 0
    private var undoBar: View? = null

    // 語音備註
    private var recorder: MediaRecorder? = null
    private var memoFile: File? = null
    private var memoStart: Long = 0
    private var pendingMemo: String? = null

    // 今日進度
    private var routine: Routine? = null
    private var lastSig: String? = null
    private val timerUpdaters = ArrayList<Runnable>()

    private val tick: Runnable = object : Runnable {
        override fun run() {
            val r = routine
            if (isNightNow() != lastNight) render()
            else if (!lastNight && r != null) {
                val now = System.currentTimeMillis()
                // 時段結束、計時超過間隔時才重畫；其餘只更新「距上次多久」的文字
                if (TodayProgress.signature(r, TodayProgress.compute(db, r, now), db, now) != lastSig) render()
                else for (u in timerUpdaters) u.run()
            }
            handler.postDelayed(this, 30_000)
        }
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing) return
        handler.postDelayed(tick, 30_000)
        askNotificationPermission()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    private fun isNightNow(): Boolean =
        DateUtil.inRange(DateUtil.minutesOfDay(System.currentTimeMillis()), Prefs.nightStart(this), Prefs.nightEnd(this))

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun render() {
        lastNight = isNightNow()
        if (lastNight) renderNight()
        else renderDay()
        if (undoLeft > 0) showUndoBar()
    }

    // ───────────── S03 日間 ─────────────

    private fun renderDay() {
        val now = System.currentTimeMillis()
        val routine = Routine.parse(db.routineJson())
        this.routine = routine
        timerUpdaters.clear()

        // 頂部列：日期、長輩稱呼、群組入口
        val top = Ui.hbox(this)
        top.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 4))
        val wk = resources.getStringArray(R.array.weekdays_short)
        top.addView(
            Ui.text(this, DateUtil.md(now) + "（" + wk[DateUtil.dayIndexInWeek(now)] + "）" + db.group()!!.elder, 22, Ui.TEXT, true),
            Ui.weight(1f)
        )
        val members = Ui.flat(this, getString(R.string.home_group)) { startActivity(Intent(this, GroupActivity::class.java)) }
        members.setTextSize(20f)
        top.addView(members, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 56)))

        val p = page()
        val fatigue = fatigueCard(false)
        if (fatigue != null) add(p, fatigue, 4)

        // 半夜起來：最上方整列，白天顯示昨晚幾次（FR-01-4）
        add(p, nightBanner(), 8)

        // 今日進度格（定時項目）
        val g = TodayProgress.compute(db, routine, now)
        lastSig = TodayProgress.signature(routine, g, db, now)
        add(
            p, TodayProgress.grid(this, routine, g, false,
                { item, slot, cell, v -> onCell(item, slot, cell, v) },
                { item, v -> record(item, null, v) }), 12
        )

        // 計時卡（不定時項目）
        val timers = Ui.hbox(this)
        for (i in Routine.TIMERS.indices) {
            val t = Routine.TIMERS[i]
            val card = TodayProgress.timerCard(this, routine, t, false) { v -> record(t, null, v) }
            timerUpdaters.add(card.tag as Runnable)
            timers.addView(
                card,
                Ui.withMargins(LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f), this, if (i == 0) 0 else 6, 0, if (i == 0) 6 else 0, 0)
            )
        }
        add(p, timers, 12)

        // 其他按鈕列：陪同就醫、其他
        val others = Ui.hbox(this)
        val ot = arrayOf(CareTypes.CLINIC, CareTypes.OTHER)
        for (i in ot.indices) {
            val b = careButton(ot[i], 72, Ui.WHITE, Ui.TEXT, false)
            others.addView(b, Ui.withMargins(Ui.weight(1f), this, if (i == 0) 0 else 6, 0, if (i == 0) 6 else 0, 0))
        }
        add(p, others, 12)

        val all = Ui.flat(this, getString(R.string.home_see_all) + " ›") { startActivity(Intent(this, TodayActivity::class.java)) }
        all.setTextSize(19f)
        add(p, all, 8)

        setScreen(top, p, NAV_HOME, true)
    }

    /** 白天的「半夜起來」橫幅：按一下記錄，下方顯示昨晚起來幾次。 */
    private fun nightBanner(): View {
        val card = Ui.card(this, Ui.WHITE)
        card.strokeColor = 0xFF2F6FD6.toInt()
        card.strokeWidth = Ui.dp(this, 3)
        val inner = Ui.vbox(this)
        inner.gravity = Gravity.CENTER
        inner.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12))
        inner.addView(centered(Ui.text(this, CareTypes.emoji(CareTypes.NIGHT) + " " + CareTypes.label(this, CareTypes.NIGHT), 26, Ui.TEXT, true)))
        val last = getString(R.string.home_last_night, lastNightCount())
        inner.addView(centered(Ui.text(this, last, 18, Ui.SUB, false)))
        card.addView(inner, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        card.minimumHeight = Ui.dp(this, 88)
        card.contentDescription = CareTypes.label(this, CareTypes.NIGHT) + "，" + last
        card.setOnClickListener { v -> record(CareTypes.NIGHT, null, v) }
        return card
    }

    /** 昨晚（昨天 12:00 到今天 12:00）半夜起來的次數。 */
    private fun lastNightCount(): Int {
        val y = DateUtil.addDays(DateUtil.dayStart(System.currentTimeMillis()), -1)
        return db.count(CareTypes.NIGHT, y + 12 * DateUtil.HOUR, DateUtil.addDays(y, 1) + 12 * DateUtil.HOUR)
    }

    /** 點進度格：未完成的格子記錄一次並放進這一格；已完成的格子展開「改時間」「撤銷」。 */
    private fun onCell(item: String, slot: Int, cell: Routine.Cell, v: View) {
        if (cell.state != Routine.DONE) {
            record(item, Routine.slotTag(slot), v)
            return
        }
        val m = PopupMenu(this, v)
        m.menu.add(0, 1, 0, R.string.today_change_time)
        m.menu.add(0, 2, 1, R.string.prog_undo)
        m.setOnMenuItemClickListener { mi ->
            if (mi.itemId == 1) changeTime(cell.record!!.id, cell.record!!.ts)
            else {
                db.deleteRecord(cell.record!!.id)
                Toast.makeText(this, R.string.home_undone, Toast.LENGTH_SHORT).show()
                render()
            }
            true
        }
        m.show()
    }

    private fun changeTime(id: Long, ts: Long) {
        val c = Calendar.getInstance()
        c.timeInMillis = ts
        TimePickerDialog(this, android.R.style.Theme_Holo_Light_Dialog_NoActionBar, { _, h, min ->
            val n = Calendar.getInstance()
            n.timeInMillis = ts
            n.set(Calendar.HOUR_OF_DAY, h)
            n.set(Calendar.MINUTE, min)
            if (n.timeInMillis > System.currentTimeMillis()) {
                Toast.makeText(this, R.string.today_future, Toast.LENGTH_SHORT).show()
            } else {
                db.updateRecordTime(id, n.timeInMillis)
                render()
            }
        }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show()
    }

    // ───────────── S04 夜間 ─────────────

    private fun renderNight() {
        val col = Ui.vbox(this)
        col.setBackgroundColor(Ui.NIGHT_BG)
        val pad = Ui.dp(this, 12)
        // 底部預留撤銷提示條的空間，提示條出現時不會擋住拇指區的按鈕
        col.setPadding(pad, pad / 2, pad, Ui.dp(this, 100))

        val top = Ui.hbox(this)
        val t = Ui.text(this, "🌙 " + getString(R.string.home_night_mode), 20, Ui.NIGHT_TEXT, true)
        top.addView(t, Ui.weight(1f))
        // 夜間也不顯示當日總次數（FR-01-14），只留進入今日紀錄的入口
        val today2 = Ui.text(this, getString(R.string.home_see_all) + " ›", 18, 0xFFB8C4CE.toInt(), false)
        today2.setOnClickListener { startActivity(Intent(this, TodayActivity::class.java)) }
        today2.setPadding(Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12))
        top.addView(today2)
        col.addView(top, Ui.matchWrap())

        val fatigue = fatigueCard(true)
        if (fatigue != null) col.addView(fatigue, Ui.withMargins(Ui.matchWrap(), this, 0, 4, 0, 8))

        // 上半部：半夜起來（佔大面積）
        val night = careButton(CareTypes.NIGHT, 0, 0xFF2B3A4A.toInt(), Ui.NIGHT_TEXT, true)
        val nlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        nlp.topMargin = Ui.dp(this, 8)
        col.addView(night, nlp)

        // 下半部：換尿布、翻身、餵藥＋更多（拇指可及）
        val row = Ui.hbox(this)
        for (q in CareTypes.NIGHT_QUICK) {
            val b = careButton(q, 120, Ui.NIGHT_CARD, Ui.WHITE, true)
            row.addView(b, Ui.withMargins(LinearLayout.LayoutParams(0, Ui.dp(this, 120), 1f), this, 4, 0, 4, 0))
        }
        val more = nightTile("⋯", getString(if (showMore) R.string.home_less else R.string.home_more)) {
            showMore = !showMore
            render()
        }
        row.addView(more, Ui.withMargins(LinearLayout.LayoutParams(0, Ui.dp(this, 120), 0.8f), this, 4, 0, 4, 0))
        col.addView(row, Ui.withMargins(Ui.matchWrap(), this, 0, 12, 0, 0))

        if (showMore) {
            val row2 = Ui.hbox(this)
            for (m in arrayOf(CareTypes.FEED, CareTypes.BATH, CareTypes.CLINIC, CareTypes.OTHER)) {
                val b = careButton(m, 96, Ui.NIGHT_CARD, Ui.WHITE, true)
                row2.addView(b, Ui.withMargins(LinearLayout.LayoutParams(0, Ui.dp(this, 96), 1f), this, 4, 0, 4, 0))
            }
            col.addView(row2, Ui.withMargins(Ui.matchWrap(), this, 0, 8, 0, 0))
        }
        setScreen(null, col, NAV_HOME, false)
    }

    private fun nightTile(icon: String, label: String, l: View.OnClickListener): MaterialCardView {
        val inner = Ui.vbox(this)
        inner.gravity = Gravity.CENTER
        inner.addView(centered(Ui.text(this, icon, 30, Ui.WHITE, true)))
        inner.addView(centered(Ui.text(this, label, 18, Ui.WHITE, false)))
        val c = Ui.card(this, Ui.NIGHT_CARD)
        c.strokeColor = 0xFF334455.toInt()
        c.addView(inner, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        c.setOnClickListener(l)
        return c
    }

    private fun centered(t: TextView): TextView {
        t.gravity = Gravity.CENTER
        return t
    }

    /** 一鍵紀錄大按鈕：圖示＋短字（FR-07-4），不顯示次數（FR-01-14）。heightDp=0 表示由版面決定高度。 */
    private fun careButton(type: String, heightDp: Int, bg: Int, fg: Int, nightMode: Boolean): View {
        val card = Ui.card(this, bg)
        if (bg != Ui.WHITE) card.strokeColor = if (nightMode) 0xFF334455.toInt() else bg
        val big = CareTypes.NIGHT == type
        val inner = if (big && !nightMode) Ui.hbox(this) else Ui.vbox(this)
        inner.gravity = Gravity.CENTER
        val icon = Ui.text(this, CareTypes.emoji(type), if (big) (if (nightMode) 64 else 36) else 32, fg, false)
        icon.gravity = Gravity.CENTER
        val label = Ui.text(this, CareTypes.label(this, type), if (big) (if (nightMode) 34 else 26) else 21, fg, true)
        label.gravity = Gravity.CENTER
        inner.addView(icon)
        if (big && !nightMode) label.setPadding(Ui.dp(this, 12), 0, 0, 0)
        inner.addView(label)
        card.addView(
            inner, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                if (heightDp == 0) ViewGroup.LayoutParams.MATCH_PARENT else Ui.dp(this, heightDp)
            )
        )
        card.contentDescription = CareTypes.label(this, type)
        if (heightDp > 0) card.minimumHeight = Ui.dp(this, Math.max(72, heightDp))
        card.setOnClickListener { v ->
            if (CareTypes.OTHER == type) showOtherMenu()
            else record(type, null, v)
        }
        return card
    }

    // ───────────── 紀錄與撤銷 ─────────────

    private fun record(type: String, sub: String?, source: View?) {
        val now = System.currentTimeMillis()
        val memo = pendingMemo
        pendingMemo = null
        undoId = db.addRecord(type, sub, now, me.id, memo)
        feedback(source)
        // 回饋只顯示剛記錄的項目與時間（如「換尿布 14:32 已記錄」），不顯示任何次數（FR-01-6）
        val otherSub = CareTypes.OTHER == type && sub != null
        undoText = "✅ " + getString(R.string.home_recorded_at, CareTypes.label(this, if (otherSub) sub else type), DateUtil.hm(now))
        undoLeft = 10
        checkFatigue()
        render()
    }

    @Suppress("DEPRECATION")
    private fun feedback(v: View?) {
        v?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        val vib = getSystemService(Vibrator::class.java)
        if (vib != null && vib.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= 26) vib.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
            else vib.vibrate(60)
        }
    }

    /** 觸發疲勞提醒時，只推播給照顧者本人，內容不顯示細節（FR-05-3、NFR-10）。 */
    private fun checkFatigue() {
        val kind = Fatigue.active(this) ?: return
        val now = System.currentTimeMillis()
        if (now < Prefs.notifiedUntil(this, kind)) return
        Prefs.setNotifiedUntil(this, kind, now + 3 * DateUtil.DAY)
        Notifier.privateReminder(this, me.id)
    }

    private val undoTick: Runnable = object : Runnable {
        override fun run() {
            undoLeft--
            if (undoLeft <= 0) {
                hideUndoBar()
                return
            }
            showUndoBar()
        }
    }

    private fun showUndoBar() {
        handler.removeCallbacks(undoTick)
        if (undoBar != null) root.removeView(undoBar)
        val night = lastNight
        val bar = Ui.hbox(this)
        bar.background = Ui.rounded(if (night) 0xFF3A4B5C.toInt() else 0xFF263238.toInt(), Ui.dp(this, 16))
        bar.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8))
        bar.elevation = Ui.dp(this, 12).toFloat()
        val msg = Ui.text(this, undoText, if (night) 22 else 19, Ui.WHITE, true)
        bar.addView(msg, Ui.weight(1f))
        val undo = Ui.primary(this, getString(R.string.home_undo, undoLeft)) {
            db.deleteRecord(undoId)
            undoLeft = 0
            hideUndoBar()
            Toast.makeText(this, R.string.home_undone, Toast.LENGTH_SHORT).show()
            render()
        }
        undo.backgroundTintList = ColorStateList.valueOf(Ui.ACCENT)
        if (night) {
            undo.setTextSize(22f)
            undo.minHeight = Ui.dp(this, 64)
        }
        bar.addView(undo)
        val lp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        lp.setMargins(Ui.dp(this, 12), 0, Ui.dp(this, 12), Ui.dp(this, 80))
        root.addView(bar, lp)
        undoBar = bar
        handler.postDelayed(undoTick, 1000)
    }

    private fun hideUndoBar() {
        handler.removeCallbacks(undoTick)
        if (undoBar != null) root.removeView(undoBar)
        undoBar = null
    }

    // ───────────── S13 疲勞提醒卡 ─────────────

    private fun fatigueCard(night: Boolean): View? {
        val kind = Fatigue.active(this) ?: return null
        val inner = Ui.vbox(this)
        val head = Ui.hbox(this)
        head.addView(
            Ui.text(this, "🔒 " + getString(R.string.private_only_you), 18, if (night) 0xFFB8C4CE.toInt() else Ui.SUB, false),
            Ui.weight(1f)
        )
        head.addView(Ui.flat(this, getString(R.string.fatigue_dismiss)) {
            Fatigue.dismiss(this, kind)
            render()
        })
        inner.addView(head)
        val msg = if (Fatigue.NIGHT == kind) getString(R.string.fatigue_msg_night) else limitMsg()
        inner.addView(Ui.text(this, msg, 20, if (night) Ui.WHITE else Ui.TEXT, true))
        val btns = Ui.hbox(this)
        btns.setPadding(0, Ui.dp(this, 10), 0, 0)
        val call = Ui.primary(this, "📞 " + getString(R.string.call_1966)) { HelperActivity.dial1966(this) }
        call.setTextSize(18f)
        call.maxLines = 1
        btns.addView(call, Ui.weight(1f))
        val gap = Ui.gap(this, 1)
        btns.addView(gap, Ui.lp(Ui.dp(this, 10), 1))
        val see = Ui.secondary(this, getString(R.string.fatigue_see_respite)) {
            val i = Intent(this, ServiceDetailActivity::class.java).putExtra("service", 3)
            HelperActivity.openGuarded(this, i)
        }
        see.setTextSize(18f)
        if (night) {
            see.setTextColor(0xFFB8E0D2.toInt())
            see.strokeColor = ColorStateList.valueOf(0xFFB8E0D2.toInt())
        }
        btns.addView(see, Ui.weight(1f))
        inner.addView(btns)
        return Ui.cardWith(this, if (night) 0xFF3A2E22.toInt() else Ui.ACCENT_LIGHT, inner)
    }

    private fun limitMsg(): String {
        var item = Fatigue.overLimitItem(this)
        if (item == null) item = CareTypes.DIAPER
        return getString(R.string.fatigue_msg_limit, CareTypes.label(this, item), Prefs.itemLimit(this, item))
    }

    // ───────────── S05 其他選單 ─────────────

    @SuppressLint("ClickableViewAccessibility")
    private fun showOtherMenu() {
        val d = BottomSheetDialog(this)
        val p = Ui.vbox(this)
        val pad = Ui.dp(this, 16)
        p.setPadding(pad, pad, pad, pad)
        p.addView(Ui.h2(this, getString(R.string.other_title)))
        val grid = GridLayout(this)
        grid.columnCount = 3
        for (s in CareTypes.SUBS) {
            val cell = Ui.vbox(this)
            cell.gravity = Gravity.CENTER
            cell.minimumHeight = Ui.dp(this, 96)
            cell.background = Ui.rounded(Ui.PRIMARY_LIGHT, Ui.dp(this, 16))
            cell.addView(centered(Ui.text(this, CareTypes.emoji(s), 30, Ui.TEXT, false)))
            cell.addView(centered(Ui.text(this, CareTypes.label(this, s), 19, Ui.TEXT, true)))
            cell.setOnClickListener { v ->
                d.dismiss()
                record(CareTypes.OTHER, s, v)
            }
            val lp = GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f))
            lp.width = 0
            lp.setMargins(Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5))
            grid.addView(cell, lp)
        }
        p.addView(grid, Ui.withMargins(Ui.matchWrap(), this, 0, 8, 0, 8))

        val memoState = Ui.sub(this, getString(R.string.other_memo_hint))
        val rec = Ui.secondary(this, "🎙️ " + getString(R.string.other_memo), null)
        rec.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_DOWN) {
                if (!startMemo()) return@setOnTouchListener true
                rec.text = "🔴 " + getString(R.string.other_memo_recording)
            } else if (e.action == MotionEvent.ACTION_UP || e.action == MotionEvent.ACTION_CANCEL) {
                val secs = stopMemo()
                rec.text = "🎙️ " + getString(R.string.other_memo)
                if (secs > 0) memoState.text = getString(R.string.other_memo_done, secs)
            }
            true
        }
        p.addView(rec, Ui.matchWrap())
        p.addView(memoState)
        p.addView(Ui.flat(this, getString(R.string.cancel)) { d.dismiss() }, Ui.withMargins(Ui.matchWrap(), this, 0, 8, 0, 0))
        d.setOnDismissListener {
            // 取消（沒有選項目）時丟掉語音備註；選了項目時 record() 已經取走
            stopMemo()
            if (pendingMemo != null) {
                File(pendingMemo!!).delete()
                pendingMemo = null
            }
        }
        d.setContentView(p)
        d.show()
    }

    private fun startMemo(): Boolean {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 2)
            return false
        }
        try {
            val dir = File(filesDir, "memos")
            dir.mkdirs()
            val f = File(dir, "memo_" + System.currentTimeMillis() + ".m4a")
            memoFile = f
            @Suppress("DEPRECATION")
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()
            recorder = r
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            // 語音備註會上傳雲端（單檔上限約 900 KB），用語音品質即可
            r.setAudioSamplingRate(16000)
            r.setAudioEncodingBitRate(32000)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            memoStart = System.currentTimeMillis()
            return true
        } catch (e: Exception) {
            recorder = null
            Toast.makeText(this, R.string.other_memo_fail, Toast.LENGTH_SHORT).show()
            return false
        }
    }

    /** 停止錄音並回傳秒數；太短（不到 1 秒）不保留。 */
    private fun stopMemo(): Int {
        val r = recorder ?: return 0
        var secs = ((System.currentTimeMillis() - memoStart) / 1000).toInt()
        try {
            r.stop()
        } catch (e: Exception) {
            secs = 0
        }
        r.release()
        recorder = null
        if (secs < 1) {
            memoFile!!.delete()
            return 0
        }
        pendingMemo = memoFile!!.absolutePath
        return secs
    }
}
