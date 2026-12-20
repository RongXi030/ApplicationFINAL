package com.example.applicationfinal.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.applicationfinal.R
import com.example.applicationfinal.data.CareTypes
import com.example.applicationfinal.logic.Routine
import com.example.applicationfinal.logic.SlotUtil
import com.example.applicationfinal.logic.WeekStats
import com.example.applicationfinal.util.DateUtil

/** S11 家人端首頁：本週照顧量、待認領時段（我來顧）、我認領的時段。家人端沒有私人區。 */
class FamilyHomeActivity : BaseActivity() {

    override fun render() {
        if (me.isCaregiver()) {
            startActivity(Intent(this, HomeActivity::class.java))
            finish()
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        db.extendSeries()
        val elder = db.group()!!.elder
        val p = page()

        // 本週照顧量卡片
        val thisWeek = DateUtil.weekStart(System.currentTimeMillis())
        val st = WeekStats(this, thisWeek)
        val wk = Ui.vbox(this)
        wk.addView(Ui.sub(this, getString(R.string.fam_week_card, elder)))
        val big = Ui.hbox(this)
        big.addView(Ui.text(this, st.total.toString(), 44, Ui.PRIMARY, true))
        big.addView(Ui.text(this, "  " + getString(R.string.times), 20, Ui.TEXT, false))
        wk.addView(big)
        val top = StringBuilder()
        var shown = 0
        var i = 0
        while (i < CareTypes.MAIN.size && shown < 4) {
            if (st.totals[i] == 0 || CareTypes.NIGHT == CareTypes.MAIN[i]) {
                i++
                continue
            }
            top.append(CareTypes.emoji(CareTypes.MAIN[i])).append(' ').append(CareTypes.label(this, CareTypes.MAIN[i]))
                .append(' ').append(st.totals[i]).append("　")
            shown++
            i++
        }
        // 與 Java 的 String.trim() 相同：只去掉 ASCII 空白，保留結尾的全形空白
        if (shown > 0) wk.addView(Ui.body(this, top.toString().trim { it <= ' ' }))
        wk.addView(Ui.text(this, getString(R.string.week_night_summary, st.nightTotal()), 19, Ui.TEXT, true))
        wk.addView(Ui.text(this, getString(R.string.fam_see_report) + " ›", 18, Ui.PRIMARY, true))
        val card: View = Ui.cardWith(this, Ui.WHITE, wk)
        card.setOnClickListener { startActivity(Intent(this, WeeklyActivity::class.java).putExtra("week", thisWeek)) }
        add(p, card, 8)

        // 今日進度（唯讀，FR-01-15）：只顯示已完成的格子與時間、距上次多久；不能記錄、不顯示「該做了」
        val now = System.currentTimeMillis()
        val routine = Routine.parse(db.routineJson())
        add(p, TodayProgress.grid(this, routine, TodayProgress.compute(db, routine, now), true, null, null), 12)
        val timers = Ui.hbox(this)
        for (k in Routine.TIMERS.indices) {
            val t: View = TodayProgress.timerCard(this, routine, Routine.TIMERS[k], true, null)
            timers.addView(
                t,
                Ui.withMargins(LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f), this, if (k == 0) 0 else 6, 0, if (k == 0) 6 else 0, 0)
            )
        }
        add(p, timers, 8)

        // 照顧者分享的喘息服務說明卡（M08）
        if (db.lastShared("respite") > 0) {
            val sh = Ui.vbox(this)
            sh.addView(Ui.text(this, "💌 " + getString(R.string.fam_shared_card), 19, Ui.TEXT, true))
            sh.addView(Ui.sub(this, getString(R.string.fam_shared_card_sub)))
            val c: View = Ui.cardWith(this, Ui.ACCENT_LIGHT, sh)
            c.setOnClickListener { RespiteCard.show(this) }
            add(p, c, 12)
        }

        // 待認領時段
        val today = DateUtil.iso(System.currentTimeMillis())
        val slots = db.slotsFrom(today)
        add(p, Ui.h2(this, getString(R.string.fam_pending)), 20)
        var pending = 0
        for (s in slots) {
            if (s.isClaimed() || SlotUtil.isPast(s)) continue
            pending++
            val row = Ui.hbox(this)
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8))
            row.background = Ui.rounded(Ui.WHITE, Ui.dp(this, 14))
            val t = Ui.text(this, SlotUtil.title(this, s), 19, Ui.TEXT, true)
            row.addView(t, Ui.weight(1f))
            val claim = Ui.primary(this, "🙋 " + getString(R.string.slot_claim)) {
                SlotDetailActivity.claim(this, db, me, s.id) { render() }
            }
            claim.backgroundTintList = ColorStateList.valueOf(Ui.ACCENT)
            row.addView(claim)
            row.setOnClickListener { startActivity(Intent(this, SlotDetailActivity::class.java).putExtra("slot", s.id)) }
            add(p, row, 8)
        }
        if (pending == 0) add(p, Ui.sub(this, getString(R.string.fam_no_pending)), 4)

        // 我認領的時段
        add(p, Ui.h2(this, getString(R.string.fam_mine)), 20)
        var mine = 0
        for (s in slots) {
            if (s.claimerId != me.id) continue
            mine++
            val row = Ui.hbox(this)
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14))
            row.background = Ui.rounded(Ui.GREEN_SLOT, Ui.dp(this, 14))
            row.addView(Ui.text(this, "✅ " + SlotUtil.title(this, s), 19, Ui.TEXT, true), Ui.weight(1f))
            row.addView(Ui.text(this, "›", 22, Ui.SUB, false))
            row.setOnClickListener { startActivity(Intent(this, SlotDetailActivity::class.java).putExtra("slot", s.id)) }
            add(p, row, 8)
        }
        if (mine == 0) add(p, Ui.sub(this, getString(R.string.fam_no_mine)), 4)

        setScreen(topBar(getString(R.string.fam_title, me.nickname), false), p, NAV_FHOME, true)
    }
}
