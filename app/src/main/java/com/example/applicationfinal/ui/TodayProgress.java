package com.example.applicationfinal.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.CareTypes;
import com.example.applicationfinal.data.Db;
import com.example.applicationfinal.logic.Routine;
import com.example.applicationfinal.util.DateUtil;
import com.google.android.material.card.MaterialCardView;

import java.util.List;

/**
 * 首頁「今日進度」：定時項目的進度格＋不定時項目的計時卡（S03、FR-01-10～15）。
 * 照顧者端可點擊記錄；家人端唯讀，只顯示已完成的格子與時間，不顯示「該做了」與超過間隔的橘色（FR-01-15）。
 */
public final class TodayProgress {
    private TodayProgress() {}

    public static final int DONE_BG = 0xFFDFF2E3, DONE_LINE = 0xFF43A047;
    public static final int DUE_BG = 0xFFFFF3DC, DUE_LINE = 0xFFF0A020;
    public static final int LATER_BG = 0xFFEEEEEE;

    public interface CellClick { void on(String item, int slot, Routine.Cell cell, View v); }

    public interface RowClick { void on(String item, View v); }

    /** 進度格。readOnly=true 時（家人端）沒有點擊、沒有橘色。 */
    public static View grid(Context c, Routine r, Routine.Cell[][] g, boolean readOnly, CellClick cellClick, RowClick rowClick) {
        LinearLayout box = Ui.vbox(c);
        box.addView(Ui.h2(c, c.getString(R.string.prog_title)));
        String[] names = c.getResources().getStringArray(R.array.routine_slots);
        int labelW = Ui.dp(c, 76);

        LinearLayout head = Ui.hbox(c);
        head.addView(new View(c), Ui.lp(labelW, 1));
        for (String n : names) {
            TextView t = Ui.text(c, n, 18, Ui.SUB, false);
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(1);
            head.addView(t, Ui.weight(1));
        }
        box.addView(head, Ui.withMargins(Ui.matchWrap(), c, 0, 10, 0, 2));

        String[] rows = r.rows();
        boolean any = false;
        for (int i = 0; i < rows.length; i++) {
            String item = rows[i];
            if (!r.rowVisible(item)) continue;
            any = true;
            LinearLayout row = Ui.hbox(c);
            TextView label = Ui.text(c, CareTypes.label(c, item), 19, Ui.TEXT, true);
            label.setMinHeight(Ui.dp(c, 56));
            label.setGravity(Gravity.CENTER_VERTICAL);
            if (!readOnly) {
                label.setTextColor(Ui.PRIMARY);
                label.setContentDescription(c.getString(R.string.prog_row_a11y, CareTypes.label(c, item)));
                label.setOnClickListener(v -> rowClick.on(item, v));
            }
            row.addView(label, Ui.lp(labelW, ViewGroup.LayoutParams.WRAP_CONTENT));
            for (int s = 0; s < Routine.SLOTS; s++) {
                Routine.Cell cell = g[i][s];
                View v = cell(c, cell, readOnly, names[s], CareTypes.label(c, item));
                int slot = s;
                if (!readOnly && cell.state != Routine.NOT_NEEDED) v.setOnClickListener(x -> cellClick.on(item, slot, cell, x));
                row.addView(v, Ui.withMargins(new LinearLayout.LayoutParams(0, Ui.dp(c, 56), 1), c, 3, 0, 3, 0));
            }
            box.addView(row, Ui.withMargins(Ui.matchWrap(), c, 0, 6, 0, 0));
        }
        if (!any) box.addView(Ui.sub(c, c.getString(R.string.prog_no_items)), Ui.withMargins(Ui.matchWrap(), c, 0, 6, 0, 0));
        return Ui.cardWith(c, Ui.WHITE, box);
    }

    private static View cell(Context c, Routine.Cell cell, boolean readOnly, String slotName, String itemName) {
        TextView t = Ui.text(c, "", 18, Ui.TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(1);
        int st = cell.state;
        if (readOnly && st == Routine.DUE) st = Routine.LATER; // 家人端不顯示「該做了」
        float rad = Ui.dp(c, 12);
        switch (st) {
            case Routine.DONE:
                t.setText(DateUtil.hm(cell.record.ts));
                t.setBackground(box(DONE_BG, DONE_LINE, Ui.dp(c, 2), rad));
                t.setContentDescription(slotName + " " + itemName + " " + DateUtil.hm(cell.record.ts));
                break;
            case Routine.DUE:
                t.setText(R.string.prog_due);
                t.setTextSize(18);
                t.setBackground(box(DUE_BG, DUE_LINE, Ui.dp(c, 3), rad));
                t.setContentDescription(slotName + " " + itemName + " " + c.getString(R.string.prog_due));
                break;
            case Routine.LATER:
                t.setBackground(box(LATER_BG, 0, 0, rad));
                t.setContentDescription(slotName + " " + itemName);
                break;
            default:
                t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                break;
        }
        return t;
    }

    private static GradientDrawable box(int bg, int line, int width, float rad) {
        GradientDrawable d = Ui.rounded(bg, rad);
        if (width > 0) d.setStroke(width, line);
        return d;
    }

    /** 計時卡：大字顯示距上次多久，卡片本身就是記錄按鈕。回傳的卡片 tag 是一個可以每分鐘呼叫的更新器。 */
    public static MaterialCardView timerCard(Context c, Routine r, String type, boolean readOnly, View.OnClickListener click) {
        LinearLayout in = Ui.vbox(c);
        in.addView(Ui.text(c, CareTypes.emoji(type) + " " + CareTypes.label(c, type), 20, Ui.TEXT, true));
        TextView since = Ui.text(c, "", 19, Ui.TEXT, false);
        in.addView(since, Ui.withMargins(Ui.matchWrap(), c, 0, 6, 0, 0));
        TextView hint = Ui.text(c, "", 18, Ui.SUB, false);
        if (!readOnly) in.addView(hint, Ui.withMargins(Ui.matchWrap(), c, 0, 2, 0, 0));
        MaterialCardView card = Ui.card(c, Ui.WHITE);
        int p = Ui.dp(c, 14);
        in.setPadding(p, p, p, p);
        card.addView(in);
        card.setMinimumHeight(Ui.dp(c, 96));
        if (!readOnly) card.setOnClickListener(click);
        Runnable update = () -> {
            long now = System.currentTimeMillis();
            long last = Db.get(c).lastTs(type);
            String s = last == 0 ? c.getString(R.string.prog_never) : c.getString(R.string.prog_since, elapsed(c, now - last));
            since.setText(s);
            boolean over = !readOnly && r.overdue(type, last, now);
            hint.setText(over ? R.string.prog_over : R.string.prog_tap);
            hint.setTextColor(over ? 0xFFB26A00 : Ui.SUB);
            card.setStrokeColor(over ? DUE_LINE : Ui.LINE);
            card.setStrokeWidth(Ui.dp(c, over ? 3 : 1));
            card.setCardBackgroundColor(over ? DUE_BG : Ui.WHITE);
            card.setContentDescription(CareTypes.label(c, type) + "，" + s + (readOnly ? "" : "，" + hint.getText()));
        };
        update.run();
        card.setTag(update);
        return card;
    }

    static String elapsed(Context c, long ms) {
        long min = Math.max(0, ms / 60_000);
        if (min >= 48 * 60) return c.getString(R.string.prog_days, (int) (min / (24 * 60)));
        if (min < 60) return c.getString(R.string.prog_m, (int) min);
        return c.getString(R.string.prog_hm, (int) (min / 60), (int) (min % 60));
    }

    /** 進度格目前的狀態摘要；變了才需要重畫（例如時段結束，格子變橘色）。 */
    public static String signature(Routine r, Routine.Cell[][] g, Db db, long now) {
        StringBuilder sb = new StringBuilder();
        for (Routine.Cell[] row : g) for (Routine.Cell cell : row) sb.append(cell.state);
        for (String t : Routine.TIMERS) sb.append(r.overdue(t, db.lastTs(t), now) ? 'o' : '-');
        return sb.toString();
    }

    public static Routine.Cell[][] compute(Db db, Routine r, long now) {
        long today = DateUtil.dayStart(now);
        List<com.example.applicationfinal.data.Models.CareRecord> list = db.records(today, DateUtil.addDays(today, 1));
        return r.grid(list, now);
    }
}
