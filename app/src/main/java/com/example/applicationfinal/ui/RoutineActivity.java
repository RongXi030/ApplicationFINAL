package com.example.applicationfinal.ui;

import android.app.TimePickerDialog;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.CareTypes;
import com.example.applicationfinal.logic.Routine;
import com.example.applicationfinal.util.DateUtil;
import com.google.android.material.checkbox.MaterialCheckBox;

/**
 * S16 設定 › 每日例行設定（FR-01-11）：哪些項目、在哪些時段要做，全部用勾選，不需打字。
 * 設定存在群組資料（雲端），換手機或家人接手時都能沿用。只有照顧者能修改。
 */
public class RoutineActivity extends BaseActivity {

    private Routine r;

    @Override
    protected void render() {
        if (!me.isCaregiver()) {
            finish();
            return;
        }
        r = Routine.parse(db.routineJson());
        String[] slotNames = getResources().getStringArray(R.array.routine_slots);
        LinearLayout p = page();

        // 定時項目與各自的時段
        add(p, Ui.h2(this, getString(R.string.routine_items)), 8);
        add(p, Ui.sub(this, getString(R.string.routine_items_hint)), 2);
        for (String item : Routine.CANDIDATES) {
            LinearLayout box = Ui.vbox(this);
            MaterialCheckBox on = check(CareTypes.emoji(item) + " " + CareTypes.label(this, item), r.has(item), 20, true);
            on.setOnCheckedChangeListener((b, v) -> {
                r.setItem(item, v);
                save();
            });
            box.addView(on);
            if (r.has(item)) {
                // 每項一排勾選框：早上、中午、晚上、睡前（字大時兩兩一列）
                LinearLayout row = null;
                for (int s = 0; s < Routine.SLOTS; s++) {
                    if (s % 2 == 0) {
                        row = Ui.hbox(this);
                        box.addView(row, Ui.matchWrap());
                    }
                    int slot = s;
                    MaterialCheckBox cb = check(slotNames[s], r.needs(item, s), 18, false);
                    cb.setOnCheckedChangeListener((b, v) -> {
                        r.setSlot(item, slot, v);
                        save();
                    });
                    row.addView(cb, Ui.weight(1));
                }
                box.setPadding(0, 0, 0, Ui.dp(this, 6));
            }
            add(p, Ui.cardWith(this, Ui.WHITE, box), 10);
        }

        // 時段時間範圍
        add(p, Ui.h2(this, getString(R.string.routine_ranges)), 24);
        for (int s = 0; s < Routine.SLOTS; s++) {
            int slot = s;
            LinearLayout row = Ui.hbox(this);
            row.addView(Ui.text(this, slotNames[s], 19, Ui.TEXT, true), Ui.lp(Ui.dp(this, 96), -2));
            row.addView(Ui.secondary(this, DateUtil.hm(r.ranges[s][0]), v -> pickTime(slot, 0)), Ui.weight(1));
            row.addView(Ui.body(this, " – "));
            row.addView(Ui.secondary(this, DateUtil.hm(r.ranges[s][1]), v -> pickTime(slot, 1)), Ui.weight(1));
            add(p, row, 8);
        }

        // 換尿布、翻身提醒間隔
        add(p, Ui.h2(this, getString(R.string.routine_interval)), 24);
        add(p, Ui.sub(this, getString(R.string.routine_interval_hint)), 2);
        for (String t : Routine.TIMERS) {
            int cur = r.interval.get(t);
            add(p, Ui.text(this, CareTypes.emoji(t) + " " + CareTypes.label(this, t), 19, Ui.TEXT, true), 12);
            LinearLayout row = Ui.hbox(this);
            row.setGravity(Gravity.CENTER);
            row.addView(Ui.secondary(this, "－", v -> {
                r.interval.put(t, Math.max(0, cur - 1));
                save();
            }), Ui.lp(Ui.dp(this, 72), Ui.dp(this, 56)));
            TextView val = Ui.text(this, cur == 0 ? getString(R.string.routine_off) : getString(R.string.routine_hours, cur), 22, Ui.TEXT, true);
            val.setGravity(Gravity.CENTER);
            row.addView(val, Ui.weight(1));
            row.addView(Ui.secondary(this, "＋", v -> {
                r.interval.put(t, Math.min(12, cur + 1));
                save();
            }), Ui.lp(Ui.dp(this, 72), Ui.dp(this, 56)));
            add(p, row, 4);
        }
        add(p, Ui.sub(this, "☁️ " + getString(R.string.routine_cloud_note)), 20);

        setScreen(topBar(getString(R.string.routine_title), true), p, null, true);
    }

    private MaterialCheckBox check(String label, boolean on, float sp, boolean bold) {
        MaterialCheckBox c = new MaterialCheckBox(this);
        c.setText(label);
        c.setTextSize(sp);
        c.setChecked(on);
        c.setMinHeight(Ui.dp(this, 52));
        if (bold) c.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return c;
    }

    /** 用滾輪調整時段的開始（which=0）或結束（which=1）。 */
    private void pickTime(int slot, int which) {
        int cur = r.ranges[slot][which];
        new TimePickerDialog(this, android.R.style.Theme_Holo_Light_Dialog_NoActionBar, (v, h, m) -> {
            int val = h * 60 + m;
            int start = which == 0 ? val : r.ranges[slot][0];
            int end = which == 1 ? val : r.ranges[slot][1];
            if (end <= start) {
                Toast.makeText(this, R.string.routine_bad_range, Toast.LENGTH_SHORT).show();
                return;
            }
            r.ranges[slot][which] = val;
            save();
        }, cur / 60, cur % 60, true).show();
    }

    private void save() {
        db.setRoutine(r.toJson());
        // 勾選框的監聽器還在執行中，延後一點再重畫；重畫後回到原本捲動的位置
        root.post(() -> {
            android.widget.ScrollView before = scroller(root);
            int y = before == null ? 0 : before.getScrollY();
            render();
            android.widget.ScrollView after = scroller(root);
            if (after != null) after.post(() -> after.scrollTo(0, y));
        });
    }

    private static android.widget.ScrollView scroller(android.view.View v) {
        if (v instanceof android.widget.ScrollView) return (android.widget.ScrollView) v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.ScrollView s = scroller(g.getChildAt(i));
                if (s != null) return s;
            }
        }
        return null;
    }
}
