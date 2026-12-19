package com.example.applicationfinal.ui;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.CareTypes;
import com.example.applicationfinal.data.Prefs;
import com.example.applicationfinal.logic.WeekStats;
import com.example.applicationfinal.util.DateUtil;
import com.example.applicationfinal.util.ShareUtil;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * S07 週報（照顧者與家人共用）。預設顯示上週（每週一自動產生，FR-02-1），
 * 只呈現照顧量，不顯示誰做得比較多（FR-02-4）。
 */
public class WeeklyActivity extends BaseActivity {

    private long week;

    @Override
    protected void onCreate(Bundle s) {
        long thisWeek = DateUtil.weekStart(System.currentTimeMillis());
        week = s != null ? s.getLong("week") : getIntent().getLongExtra("week", DateUtil.addDays(thisWeek, -7));
        super.onCreate(s);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong("week", week);
    }

    private long thisWeek() {
        return DateUtil.weekStart(System.currentTimeMillis());
    }

    @Override
    protected void render() {
        WeekStats st = new WeekStats(this, week);
        String elder = db.group().elder;

        MaterialButton speakBtn = Ui.speaker(this, v -> speak(st.summary(this, elder)));
        MaterialButton langBtn = Ui.flat(this, "vi".equals(lang()) ? "中文" : "VI", v -> {
            db.setUserLang(me.id, "vi".equals(lang()) ? "zh" : "vi"); // 只影響自己
            recreate();
        });
        langBtn.setContentDescription(getString(R.string.language));
        View top = topBar(getString(R.string.week_title), false, speakBtn, langBtn);

        LinearLayout p = page();

        // 週次切換
        LinearLayout nav = Ui.hbox(this);
        MaterialButton prev = Ui.secondary(this, "‹", v -> {
            week = DateUtil.addDays(week, -7);
            render();
        });
        prev.setContentDescription(getString(R.string.prev_week));
        nav.addView(prev, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 56)));
        LinearLayout mid = Ui.vbox(this);
        mid.setGravity(Gravity.CENTER);
        TextView range = Ui.h2(this, DateUtil.md(week) + " – " + DateUtil.md(DateUtil.addDays(week, 6)));
        range.setGravity(Gravity.CENTER);
        mid.addView(range);
        String tag = week == thisWeek() ? getString(R.string.week_current)
                : week == DateUtil.addDays(thisWeek(), -7) ? getString(R.string.week_last) : "";
        if (!tag.isEmpty()) {
            TextView tg = Ui.sub(this, tag);
            tg.setGravity(Gravity.CENTER);
            mid.addView(tg);
        }
        nav.addView(mid, Ui.weight(1));
        MaterialButton next = Ui.secondary(this, "›", v -> {
            week = DateUtil.addDays(week, 7);
            render();
        });
        next.setContentDescription(getString(R.string.next_week));
        next.setEnabled(week < thisWeek());
        nav.addView(next, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 56)));
        add(p, nav, 4);

        // 總量卡片
        LinearLayout sum = Ui.vbox(this);
        sum.addView(Ui.text(this, getString(R.string.week_total_title, elder), 18, Ui.SUB, false));
        LinearLayout big = Ui.hbox(this);
        big.addView(Ui.text(this, String.valueOf(st.total), 44, Ui.PRIMARY, true));
        big.addView(Ui.text(this, "  " + getString(R.string.times), 20, Ui.TEXT, false));
        big.addView(Ui.gap(this, 1), Ui.weight(1));
        big.addView(delta(st.total - st.prevTotal, 20));
        sum.addView(big);
        sum.addView(Ui.text(this, getString(R.string.week_night_summary, st.nightTotal()), 20, Ui.TEXT, true));
        add(p, Ui.cardWith(this, Ui.WHITE, sum), 12);

        // 各項次數長條圖（點長條看每日次數）
        add(p, Ui.h2(this, getString(R.string.week_items)), 20);
        add(p, Ui.sub(this, getString(R.string.week_items_hint)), 2);
        LinearLayout chart = Ui.vbox(this);
        int max = 1;
        for (int v : st.totals) max = Math.max(max, v);
        for (int i = 0; i < CareTypes.MAIN.length; i++) {
            chart.addView(barRow(st, i, max), Ui.withMargins(Ui.matchWrap(), this, 0, 6, 0, 6));
        }
        add(p, Ui.cardWith(this, Ui.WHITE, chart), 8);

        // 每晚半夜起來折線圖
        add(p, Ui.h2(this, getString(R.string.week_nights)), 20);
        LineChartView line = new LineChartView(this);
        line.setData(st.nights, getResources().getStringArray(R.array.weekdays_short), 0xFF3D5A80, false);
        add(p, Ui.cardWith(this, Ui.WHITE, line), 8);

        add(p, Ui.sub(this, "ⓘ " + getString(R.string.week_no_compare)), 16);

        if (me.isCaregiver()) {
            add(p, Ui.primary(this, getString(R.string.week_share_line), v -> shareImage(st, elder)), 16);
        }
        add(p, Ui.secondary(this, getString(R.string.week_history), v -> history()), 12);

        setScreen(top, p, NAV_WEEK, true);
    }

    private TextView delta(int d, float sp) {
        String s;
        int color;
        if (d > 0) {
            s = "▲ " + d;
            color = Ui.ACCENT;
        } else if (d < 0) {
            s = "▼ " + (-d);
            color = Ui.PRIMARY;
        } else {
            s = "＝";
            color = Ui.SUB;
        }
        TextView t = Ui.text(this, s, sp, color, true);
        t.setContentDescription(getString(R.string.week_vs_prev) + " " + s);
        return t;
    }

    private View barRow(WeekStats st, int i, int max) {
        String type = CareTypes.MAIN[i];
        LinearLayout row = Ui.hbox(this);
        row.setMinimumHeight(Ui.dp(this, 48));
        TextView lbl = Ui.text(this, CareTypes.emoji(type) + " " + CareTypes.label(this, type), 18, Ui.TEXT, false);
        lbl.setMaxLines(1);
        row.addView(lbl, Ui.lp(Ui.dp(this, 120), -2));
        FrameLayout track = new FrameLayout(this);
        View bar = new View(this);
        bar.setBackground(Ui.rounded(CareTypes.NIGHT.equals(type) ? 0xFF3D5A80 : Ui.PRIMARY, Ui.dp(this, 6)));
        track.addView(bar, new FrameLayout.LayoutParams(0, Ui.dp(this, 22), Gravity.CENTER_VERTICAL));
        track.post(() -> {
            ViewGroup.LayoutParams lp = bar.getLayoutParams();
            lp.width = st.totals[i] == 0 ? Ui.dp(this, 3) : Math.max(Ui.dp(this, 6), track.getWidth() * st.totals[i] / max);
            bar.setLayoutParams(lp);
        });
        row.addView(track, new LinearLayout.LayoutParams(0, Ui.dp(this, 28), 1));
        TextView n = Ui.text(this, String.valueOf(st.totals[i]), 19, Ui.TEXT, true);
        n.setGravity(Gravity.END);
        row.addView(n, Ui.lp(Ui.dp(this, 44), -2));
        TextView d = delta(st.totals[i] - st.prevTotals[i], 18);
        d.setGravity(Gravity.END);
        row.addView(d, Ui.lp(Ui.dp(this, 64), -2));
        row.setOnClickListener(v -> daily(st, i));
        row.setContentDescription(CareTypes.label(this, type) + " " + st.totals[i]);
        return row;
    }

    private void daily(WeekStats st, int i) {
        LineChartView c = new LineChartView(this);
        c.setData(st.daily[i], getResources().getStringArray(R.array.weekdays_short), Ui.PRIMARY, true);
        c.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.week_daily_title, CareTypes.label(this, CareTypes.MAIN[i])))
                .setView(c)
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    private void history() {
        List<String> items = new ArrayList<>();
        List<Long> weeks = new ArrayList<>();
        for (int k = 1; k <= 8; k++) {
            long w = DateUtil.addDays(thisWeek(), -7 * k);
            int total = db.count(w, DateUtil.addDays(w, 7));
            items.add(DateUtil.md(w) + " – " + DateUtil.md(DateUtil.addDays(w, 6)) + "　" + getString(R.string.week_hist_item, total));
            weeks.add(w);
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.week_history)
                .setItems(items.toArray(new String[0]), (d, which) -> {
                    week = weeks.get(which);
                    render();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void shareImage(WeekStats st, String elder) {
        Ui.confirm(this, getString(R.string.week_share_q), () -> {
            List<String> lines = new ArrayList<>();
            lines.add(getString(R.string.week_card_total, st.total));
            for (int i = 0; i < CareTypes.MAIN.length; i++) {
                if (st.totals[i] > 0) lines.add(CareTypes.emoji(CareTypes.MAIN[i]) + " " + CareTypes.label(this, CareTypes.MAIN[i]) + "　" + st.totals[i]);
            }
            StringBuilder nights = new StringBuilder();
            String[] wk = getResources().getStringArray(R.array.weekdays_short);
            for (int i = 0; i < 7; i++) nights.append(wk[i]).append(" ").append(st.nights[i]).append("　");
            lines.add("🌙 " + getString(R.string.week_nights) + "：" + nights.toString().trim());
            String title = getString(R.string.week_card_title, elder);
            String sub = DateUtil.ymd(st.weekStart) + " – " + DateUtil.md(DateUtil.addDays(st.weekStart, 6));
            ShareUtil.shareImage(this, ShareUtil.card(title, sub, lines, Ui.PRIMARY, getString(R.string.app_name)),
                    st.summary(this, elder));
        });
    }
}
