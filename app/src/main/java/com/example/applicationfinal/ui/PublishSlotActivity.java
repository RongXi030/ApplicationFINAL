package com.example.applicationfinal.ui;

import android.view.Gravity;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.Prefs;
import com.example.applicationfinal.logic.SlotUtil;
import com.example.applicationfinal.notify.Notifier;
import com.example.applicationfinal.util.DateUtil;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** S10 發布「需要人手」：用選的，不需打字（FR-04-5）。 */
public class PublishSlotActivity extends BaseActivity {

    private final TreeSet<String> dates = new TreeSet<>();
    private int period = SlotUtil.FULL;
    private boolean repeat, withNotes;
    private boolean built;

    @Override
    protected void render() {
        if (!me.isCaregiver()) {
            finish();
            return;
        }
        if (built) return;
        built = true;
        LinearLayout p = page();

        add(p, Ui.h2(this, getString(R.string.pub_dates)), 4);
        add(p, Ui.sub(this, getString(R.string.pub_dates_hint)), 2);
        GridLayout g = new GridLayout(this);
        g.setColumnCount(7);
        String[] wk = getResources().getStringArray(R.array.weekdays_short);
        for (String w : wk) {
            TextView t = Ui.text(this, w, 18, Ui.SUB, true);
            t.setGravity(Gravity.CENTER);
            g.addView(t, cellLp());
        }
        long today = DateUtil.dayStart(System.currentTimeMillis());
        long first = DateUtil.weekStart(today);
        // 7 欄放不下 18sp 的「月/日」，格子只寫日，月份範圍寫在上方
        add(p, Ui.body(this, DateUtil.md(first) + " – " + DateUtil.md(DateUtil.addDays(first, 34))), 6);
        for (int i = 0; i < 35; i++) {
            long d = DateUtil.addDays(first, i);
            String iso = DateUtil.iso(d);
            boolean past = d < today;
            String md = DateUtil.md(d);
            String day = md.substring(md.indexOf('/') + 1);
            // 每月 1 日標出月份，跨月時看得出來
            TextView cell = Ui.text(this, "1".equals(day) ? md : day, 18, past ? Ui.LINE : Ui.TEXT, false);
            cell.setMaxLines(1);
            cell.setContentDescription(md);
            cell.setGravity(Gravity.CENTER);
            cell.setMinHeight(Ui.dp(this, 52));
            cell.setBackground(Ui.rounded(Ui.WHITE, Ui.dp(this, 10)));
            if (!past) {
                cell.setOnClickListener(v -> {
                    if (dates.contains(iso)) {
                        dates.remove(iso);
                        cell.setBackground(Ui.rounded(Ui.WHITE, Ui.dp(this, 10)));
                        cell.setTextColor(Ui.TEXT);
                    } else {
                        dates.add(iso);
                        cell.setBackground(Ui.rounded(Ui.PRIMARY, Ui.dp(this, 10)));
                        cell.setTextColor(Ui.WHITE);
                    }
                });
            }
            g.addView(cell, cellLp());
        }
        add(p, g, 8);

        add(p, Ui.h2(this, getString(R.string.pub_period)), 20);
        MaterialButtonToggleGroup tg = new MaterialButtonToggleGroup(this);
        tg.setSingleSelection(true);
        tg.setSelectionRequired(true);
        for (int i = 0; i < 4; i++) {
            MaterialButton b = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            b.setId(100 + i);
            b.setText(SlotUtil.period(this, i));
            b.setTextSize(18);
            b.setMinHeight(Ui.dp(this, 56));
            b.setCheckable(true);
            b.setPadding(0, 0, 0, 0);
            tg.addView(b, Ui.weight(1));
        }
        tg.check(100 + period);
        tg.addOnButtonCheckedListener((gg, id, checked) -> { if (checked) period = id - 100; });
        add(p, tg, 8);
        add(p, Ui.sub(this, getString(R.string.pub_period_hint)), 4);

        MaterialSwitch rep = sw(getString(R.string.pub_repeat), false);
        rep.setOnCheckedChangeListener((b, on) -> repeat = on);
        add(p, rep, 20);
        add(p, Ui.sub(this, getString(R.string.pub_repeat_hint)), 0);
        MaterialSwitch notes = sw(getString(R.string.pub_with_notes), false);
        notes.setOnCheckedChangeListener((b, on) -> withNotes = on);
        add(p, notes, 12);

        add(p, Ui.primary(this, getString(R.string.pub_publish), v -> publish()), 24);
        setScreen(topBar(getString(R.string.pub_title), true), p, null, true);
    }

    private MaterialSwitch sw(String label, boolean on) {
        MaterialSwitch s = new MaterialSwitch(this);
        s.setText(label);
        s.setTextSize(19);
        s.setChecked(on);
        s.setMinHeight(Ui.dp(this, 56));
        return s;
    }

    private GridLayout.LayoutParams cellLp() {
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
        lp.width = 0;
        lp.setMargins(Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2));
        return lp;
    }

    private void publish() {
        if (dates.isEmpty()) {
            Toast.makeText(this, R.string.pub_need_date, Toast.LENGTH_SHORT).show();
            return;
        }
        List<String> titles = new ArrayList<>();
        for (String d : dates) titles.add(d.substring(5).replace('-', '/') + " " + SlotUtil.period(this, period));
        Ui.confirm(this, getString(R.string.pub_confirm, android.text.TextUtils.join("、", titles)), () -> {
            List<String> created = new ArrayList<>();
            for (String d : dates) {
                if (db.slotExists(d, period)) continue;
                long id = db.addSlot(d, period, 0, withNotes);
                if (repeat) db.setSeries(id, id);
                created.add(d);
            }
            if (repeat) db.extendSeries();
            if (created.isEmpty()) {
                Toast.makeText(this, R.string.pub_exists, Toast.LENGTH_SHORT).show();
                return;
            }
            final List<String> fCreated = created;
            final int fPeriod = period;
            Notifier.toFamily(this, Prefs.N_SCHEDULE, lc -> {
                List<String> t = new ArrayList<>();
                String[] wk = lc.getResources().getStringArray(R.array.weekdays);
                for (String d : fCreated) {
                    long ms = DateUtil.parseIso(d);
                    t.add(wk[DateUtil.dayIndexInWeek(ms)] + " " + DateUtil.md(ms));
                }
                return lc.getString(R.string.notif_need_help, android.text.TextUtils.join("、", t), SlotUtil.period(lc, fPeriod));
            });
            Toast.makeText(this, R.string.pub_done, Toast.LENGTH_LONG).show();
            finish();
        });
    }
}
