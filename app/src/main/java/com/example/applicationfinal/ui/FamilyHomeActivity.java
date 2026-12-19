package com.example.applicationfinal.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.CareTypes;
import com.example.applicationfinal.data.Models;
import com.example.applicationfinal.logic.Routine;
import com.example.applicationfinal.logic.SlotUtil;
import com.example.applicationfinal.logic.WeekStats;
import com.example.applicationfinal.util.DateUtil;
import com.google.android.material.button.MaterialButton;

import java.util.List;

/** S11 家人端首頁：本週照顧量、待認領時段（我來顧）、我認領的時段。家人端沒有私人區。 */
public class FamilyHomeActivity extends BaseActivity {

    @Override
    protected void render() {
        if (me.isCaregiver()) {
            startActivity(new Intent(this, HomeActivity.class));
            finish();
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        db.extendSeries();
        String elder = db.group().elder;
        LinearLayout p = page();

        // 本週照顧量卡片
        long thisWeek = DateUtil.weekStart(System.currentTimeMillis());
        WeekStats st = new WeekStats(this, thisWeek);
        LinearLayout wk = Ui.vbox(this);
        wk.addView(Ui.sub(this, getString(R.string.fam_week_card, elder)));
        LinearLayout big = Ui.hbox(this);
        big.addView(Ui.text(this, String.valueOf(st.total), 44, Ui.PRIMARY, true));
        big.addView(Ui.text(this, "  " + getString(R.string.times), 20, Ui.TEXT, false));
        wk.addView(big);
        StringBuilder top = new StringBuilder();
        int shown = 0;
        for (int i = 0; i < CareTypes.MAIN.length && shown < 4; i++) {
            if (st.totals[i] == 0 || CareTypes.NIGHT.equals(CareTypes.MAIN[i])) continue;
            top.append(CareTypes.emoji(CareTypes.MAIN[i])).append(' ').append(CareTypes.label(this, CareTypes.MAIN[i]))
                    .append(' ').append(st.totals[i]).append("　");
            shown++;
        }
        if (shown > 0) wk.addView(Ui.body(this, top.toString().trim()));
        wk.addView(Ui.text(this, getString(R.string.week_night_summary, st.nightTotal()), 19, Ui.TEXT, true));
        wk.addView(Ui.text(this, getString(R.string.fam_see_report) + " ›", 18, Ui.PRIMARY, true));
        android.view.View card = Ui.cardWith(this, Ui.WHITE, wk);
        card.setOnClickListener(v -> startActivity(new Intent(this, WeeklyActivity.class).putExtra("week", thisWeek)));
        add(p, card, 8);

        // 今日進度（唯讀，FR-01-15）：只顯示已完成的格子與時間、距上次多久；不能記錄、不顯示「該做了」
        long now = System.currentTimeMillis();
        Routine routine = Routine.parse(db.routineJson());
        add(p, TodayProgress.grid(this, routine, TodayProgress.compute(db, routine, now), true, null, null), 12);
        LinearLayout timers = Ui.hbox(this);
        for (int i = 0; i < Routine.TIMERS.length; i++) {
            android.view.View t = TodayProgress.timerCard(this, routine, Routine.TIMERS[i], true, null);
            timers.addView(t, Ui.withMargins(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1), this, i == 0 ? 0 : 6, 0, i == 0 ? 6 : 0, 0));
        }
        add(p, timers, 8);

        // 照顧者分享的喘息服務說明卡（M08）
        if (db.lastShared("respite") > 0) {
            LinearLayout sh = Ui.vbox(this);
            sh.addView(Ui.text(this, "💌 " + getString(R.string.fam_shared_card), 19, Ui.TEXT, true));
            sh.addView(Ui.sub(this, getString(R.string.fam_shared_card_sub)));
            android.view.View c = Ui.cardWith(this, Ui.ACCENT_LIGHT, sh);
            c.setOnClickListener(v -> RespiteCard.show(this));
            add(p, c, 12);
        }

        // 待認領時段
        String today = DateUtil.iso(System.currentTimeMillis());
        List<Models.Slot> slots = db.slotsFrom(today);
        add(p, Ui.h2(this, getString(R.string.fam_pending)), 20);
        int pending = 0;
        for (Models.Slot s : slots) {
            if (s.isClaimed() || SlotUtil.isPast(s)) continue;
            pending++;
            LinearLayout row = Ui.hbox(this);
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
            row.setBackground(Ui.rounded(Ui.WHITE, Ui.dp(this, 14)));
            TextView t = Ui.text(this, SlotUtil.title(this, s), 19, Ui.TEXT, true);
            row.addView(t, Ui.weight(1));
            MaterialButton claim = Ui.primary(this, "🙋 " + getString(R.string.slot_claim), v ->
                    SlotDetailActivity.claim(this, db, me, s.id, this::render));
            claim.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
            row.addView(claim);
            row.setOnClickListener(v -> startActivity(new Intent(this, SlotDetailActivity.class).putExtra("slot", s.id)));
            add(p, row, 8);
        }
        if (pending == 0) add(p, Ui.sub(this, getString(R.string.fam_no_pending)), 4);

        // 我認領的時段
        add(p, Ui.h2(this, getString(R.string.fam_mine)), 20);
        int mine = 0;
        for (Models.Slot s : slots) {
            if (s.claimerId != me.id) continue;
            mine++;
            LinearLayout row = Ui.hbox(this);
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
            row.setBackground(Ui.rounded(Ui.GREEN_SLOT, Ui.dp(this, 14)));
            row.addView(Ui.text(this, "✅ " + SlotUtil.title(this, s), 19, Ui.TEXT, true), Ui.weight(1));
            row.addView(Ui.text(this, "›", 22, Ui.SUB, false));
            row.setOnClickListener(v -> startActivity(new Intent(this, SlotDetailActivity.class).putExtra("slot", s.id)));
            add(p, row, 8);
        }
        if (mine == 0) add(p, Ui.sub(this, getString(R.string.fam_no_mine)), 4);

        setScreen(topBar(getString(R.string.fam_title, me.nickname), false), p, NAV_FHOME, true);
    }
}
