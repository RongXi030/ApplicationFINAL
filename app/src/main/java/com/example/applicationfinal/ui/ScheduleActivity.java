package com.example.applicationfinal.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.Models;
import com.example.applicationfinal.logic.SlotUtil;
import com.example.applicationfinal.util.DateUtil;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** S09 照顧班表：週／月檢視；灰＝等待認領、綠＝已認領、淡色＝已完成（M04）。 */
public class ScheduleActivity extends BaseActivity {

    private boolean month;
    private long anchor = System.currentTimeMillis();

    @Override
    protected void onCreate(Bundle s) {
        super.onCreate(s);
        if (s != null) {
            month = s.getBoolean("month");
            anchor = s.getLong("anchor", anchor);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("month", month);
        out.putLong("anchor", anchor);
    }

    @Override
    protected void render() {
        db.extendSeries();
        LinearLayout p = page();

        MaterialButtonToggleGroup toggle = new MaterialButtonToggleGroup(this);
        toggle.setSingleSelection(true);
        toggle.setSelectionRequired(true);
        MaterialButton wBtn = toggleBtn(getString(R.string.sched_week), 11);
        MaterialButton mBtn = toggleBtn(getString(R.string.sched_month), 12);
        toggle.addView(wBtn, Ui.weight(1));
        toggle.addView(mBtn, Ui.weight(1));
        toggle.check(month ? 12 : 11);
        toggle.addOnButtonCheckedListener((g, id, checked) -> {
            if (!checked) return;
            month = id == 12;
            render();
        });
        add(p, toggle, 4);

        long start, end;
        String rangeLabel;
        if (month) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(DateUtil.dayStart(anchor));
            c.set(Calendar.DAY_OF_MONTH, 1);
            start = c.getTimeInMillis();
            c.add(Calendar.MONTH, 1);
            end = DateUtil.addDays(c.getTimeInMillis(), -1);
            rangeLabel = new java.text.SimpleDateFormat("yyyy / M", java.util.Locale.US).format(new java.util.Date(start));
        } else {
            start = DateUtil.weekStart(anchor);
            end = DateUtil.addDays(start, 6);
            rangeLabel = DateUtil.md(start) + " – " + DateUtil.md(end);
        }

        LinearLayout nav = Ui.hbox(this);
        nav.addView(Ui.secondary(this, "‹", v -> shift(-1)), Ui.lp(Ui.dp(this, 64), Ui.dp(this, 56)));
        TextView range = Ui.h2(this, rangeLabel);
        range.setGravity(Gravity.CENTER);
        range.setOnClickListener(v -> {
            anchor = System.currentTimeMillis();
            render();
        });
        nav.addView(range, Ui.weight(1));
        nav.addView(Ui.secondary(this, "›", v -> shift(1)), Ui.lp(Ui.dp(this, 64), Ui.dp(this, 56)));
        add(p, nav, 12);
        add(p, legend(), 8);

        List<Models.Slot> slots = db.slots(DateUtil.iso(start), DateUtil.iso(end));
        if (month) add(p, monthGrid(start, end, slots), 8);
        else weekList(p, start, slots);

        if (me.isCaregiver()) {
            add(p, Ui.sub(this, getString(R.string.sched_hint_cg)), 16);
            p.addView(Ui.gap(this, 80));
        } else {
            add(p, Ui.sub(this, getString(R.string.sched_hint_fam)), 16);
        }

        setScreen(topBar(getString(R.string.sched_title), false), p, NAV_SCHEDULE, true);

        if (me.isCaregiver()) {
            ExtendedFloatingActionButton fab = new ExtendedFloatingActionButton(this);
            fab.setText(getString(R.string.sched_need_help));
            fab.setTextSize(19);
            fab.setIconResource(android.R.drawable.ic_input_add);
            fab.setBackgroundColor(Ui.ACCENT);
            fab.setTextColor(Ui.WHITE);
            fab.setIconTint(android.content.res.ColorStateList.valueOf(Ui.WHITE));
            fab.setOnClickListener(v -> startActivity(new Intent(this, PublishSlotActivity.class)));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
            lp.setMargins(0, 0, Ui.dp(this, 16), Ui.dp(this, 88));
            root.addView(fab, lp);
        }
    }

    private MaterialButton toggleBtn(String label, int id) {
        MaterialButton b = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setId(id);
        b.setText(label);
        b.setTextSize(18);
        b.setMinHeight(Ui.dp(this, 52));
        b.setCheckable(true);
        return b;
    }

    private void shift(int dir) {
        if (month) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(anchor);
            c.set(Calendar.DAY_OF_MONTH, 1);
            c.add(Calendar.MONTH, dir);
            anchor = c.getTimeInMillis();
        } else {
            anchor = DateUtil.addDays(anchor, 7 * dir);
        }
        render();
    }

    private View legend() {
        LinearLayout l = Ui.hbox(this);
        // 三個圖例平分寬度，字太長（越南文）時自動換行
        l.addView(legendItem(Ui.GRAY_SLOT, getString(R.string.slot_pending)), Ui.weight(1));
        l.addView(legendItem(Ui.GREEN_SLOT, getString(R.string.legend_claimed)), Ui.weight(1));
        l.addView(legendItem(Ui.DONE_SLOT, getString(R.string.legend_done)), Ui.weight(1));
        return l;
    }

    private View legendItem(int color, String label) {
        LinearLayout i = Ui.hbox(this);
        View box = new View(this);
        box.setBackground(Ui.rounded(color, Ui.dp(this, 4)));
        i.addView(box, Ui.lp(Ui.dp(this, 18), Ui.dp(this, 18)));
        i.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Ui.text(this, label, 18, Ui.SUB, false);
        t.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 4), 0);
        i.addView(t, Ui.weight(1));
        return i;
    }

    static int slotColor(Models.Slot s) {
        switch (SlotUtil.status(s)) {
            case SlotUtil.STATUS_DONE: return Ui.DONE_SLOT;
            case SlotUtil.STATUS_CLAIMED: return Ui.GREEN_SLOT;
            default: return Ui.GRAY_SLOT;
        }
    }

    private void weekList(LinearLayout p, long start, List<Models.Slot> slots) {
        String[] wk = getResources().getStringArray(R.array.weekdays);
        String todayIso = DateUtil.iso(System.currentTimeMillis());
        for (int i = 0; i < 7; i++) {
            long d = DateUtil.addDays(start, i);
            String iso = DateUtil.iso(d);
            LinearLayout day = Ui.vbox(this);
            day.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            day.setBackground(Ui.rounded(Ui.WHITE, Ui.dp(this, 14)));
            TextView h = Ui.text(this, wk[i] + "  " + DateUtil.md(d) + (iso.equals(todayIso) ? "（" + getString(R.string.today) + "）" : ""),
                    18, iso.equals(todayIso) ? Ui.PRIMARY : Ui.TEXT, true);
            day.addView(h);
            boolean any = false;
            for (Models.Slot s : slots) {
                if (!s.date.equals(iso)) continue;
                any = true;
                day.addView(slotChip(s), Ui.withMargins(Ui.matchWrap(), this, 0, 6, 0, 0));
            }
            if (!any) day.addView(Ui.text(this, "—", 18, Ui.LINE, false));
            add(p, day, 8);
        }
    }

    private View slotChip(Models.Slot s) {
        LinearLayout chip = Ui.hbox(this);
        chip.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        chip.setBackground(Ui.rounded(slotColor(s), Ui.dp(this, 12)));
        chip.setMinimumHeight(Ui.dp(this, 52));
        chip.addView(Ui.text(this, SlotUtil.period(this, s.period) + (s.series > 0 ? " 🔁" : ""), 18, Ui.TEXT, true), Ui.weight(1));
        chip.addView(Ui.text(this, SlotUtil.statusText(this, db, s), 18, Ui.SUB, false));
        chip.setOnClickListener(v -> openSlot(s.id));
        return chip;
    }

    private View monthGrid(long start, long end, List<Models.Slot> slots) {
        GridLayout g = new GridLayout(this);
        g.setColumnCount(7);
        String[] wk = getResources().getStringArray(R.array.weekdays_short);
        for (String w : wk) {
            TextView t = Ui.text(this, w, 18, Ui.SUB, true);
            t.setGravity(Gravity.CENTER);
            g.addView(t, cellLp());
        }
        int lead = DateUtil.dayIndexInWeek(start);
        for (int i = 0; i < lead; i++) g.addView(new View(this), cellLp());
        String todayIso = DateUtil.iso(System.currentTimeMillis());
        for (long d = start; d <= end; d = DateUtil.addDays(d, 1)) {
            String iso = DateUtil.iso(d);
            LinearLayout cell = Ui.vbox(this);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
            cell.setMinimumHeight(Ui.dp(this, 64));
            cell.setBackground(Ui.rounded(iso.equals(todayIso) ? Ui.PRIMARY_LIGHT : Ui.WHITE, Ui.dp(this, 10)));
            TextView num = Ui.text(this, DateUtil.md(d).split("/")[1], 18, Ui.TEXT, iso.equals(todayIso));
            num.setGravity(Gravity.CENTER);
            cell.addView(num);
            List<Models.Slot> daySlots = new ArrayList<>();
            for (Models.Slot s : slots) {
                if (!s.date.equals(iso)) continue;
                daySlots.add(s);
                View bar = new View(this);
                bar.setBackground(Ui.rounded(s.isClaimed() ? 0xFF4CAF7A : 0xFF9E9E9E, Ui.dp(this, 3)));
                cell.addView(bar, Ui.withMargins(Ui.lp(Ui.dp(this, 30), Ui.dp(this, 6)), this, 0, 3, 0, 0));
            }
            if (!daySlots.isEmpty()) {
                cell.setOnClickListener(v -> {
                    if (daySlots.size() == 1) {
                        openSlot(daySlots.get(0).id);
                        return;
                    }
                    String[] names = new String[daySlots.size()];
                    for (int k = 0; k < names.length; k++) {
                        Models.Slot s = daySlots.get(k);
                        names[k] = SlotUtil.period(this, s.period) + "　" + SlotUtil.statusText(this, db, s);
                    }
                    new MaterialAlertDialogBuilder(this).setTitle(DateUtil.ymd(DateUtil.parseIso(iso)))
                            .setItems(names, (dd, which) -> openSlot(daySlots.get(which).id)).show();
                });
            }
            g.addView(cell, cellLp());
        }
        return g;
    }

    private GridLayout.LayoutParams cellLp() {
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
        lp.width = 0;
        lp.setMargins(Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2));
        return lp;
    }

    private void openSlot(long id) {
        startActivity(new Intent(this, SlotDetailActivity.class).putExtra("slot", id));
    }
}
