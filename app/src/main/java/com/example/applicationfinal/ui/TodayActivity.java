package com.example.applicationfinal.ui;

import android.app.TimePickerDialog;
import android.media.MediaPlayer;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.CareTypes;
import com.example.applicationfinal.data.Models;
import com.example.applicationfinal.util.DateUtil;
import com.google.android.material.button.MaterialButton;

import java.util.Calendar;
import java.util.List;

/** S06 今日紀錄（時間軸）。當日的紀錄可改時間或刪除（FR-01-9）。只有照顧者能進入。 */
public class TodayActivity extends BaseActivity {

    private long day = DateUtil.dayStart(System.currentTimeMillis());
    private MediaPlayer player;

    @Override
    protected void render() {
        if (!me.isCaregiver()) {
            finish();
            return;
        }
        LinearLayout p = page();
        LinearLayout dateRow = Ui.hbox(this);
        MaterialButton prev = Ui.secondary(this, "‹", v -> {
            day = DateUtil.addDays(day, -1);
            render();
        });
        prev.setContentDescription(getString(R.string.prev_day));
        dateRow.addView(prev, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 56)));
        String[] wk = getResources().getStringArray(R.array.weekdays);
        boolean isToday = day == DateUtil.dayStart(System.currentTimeMillis());
        TextView date = Ui.h2(this, DateUtil.ymd(day) + " " + wk[DateUtil.dayIndexInWeek(day)] + (isToday ? "（" + getString(R.string.today) + "）" : ""));
        date.setGravity(Gravity.CENTER);
        dateRow.addView(date, Ui.weight(1));
        MaterialButton next = Ui.secondary(this, "›", v -> {
            day = DateUtil.addDays(day, 1);
            render();
        });
        next.setContentDescription(getString(R.string.next_day));
        next.setEnabled(!isToday);
        dateRow.addView(next, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 56)));
        add(p, dateRow, 4);

        List<Models.CareRecord> list = db.records(day, DateUtil.addDays(day, 1));
        add(p, Ui.sub(this, getString(R.string.today_total, list.size())), 12);
        if (list.isEmpty()) add(p, Ui.body(this, getString(R.string.today_empty)), 24);

        boolean editable = isToday;
        for (int i = list.size() - 1; i >= 0; i--) {
            Models.CareRecord r = list.get(i);
            LinearLayout row = Ui.hbox(this);
            row.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10));
            row.setBackground(Ui.rounded(Ui.WHITE, Ui.dp(this, 14)));
            row.addView(Ui.text(this, DateUtil.hm(r.ts), 20, Ui.PRIMARY, true), Ui.lp(Ui.dp(this, 72), -2));
            row.addView(Ui.text(this, CareTypes.recordEmoji(r) + "  " + CareTypes.recordLabel(this, r), 20, Ui.TEXT, false), Ui.weight(1));
            if (r.memoPath != null) row.addView(Ui.speaker(this, v -> play(r.memoPath)));
            if (editable) {
                MaterialButton more = Ui.flat(this, "⋯", null);
                more.setTextSize(24);
                more.setContentDescription(getString(R.string.today_more));
                more.setOnClickListener(v -> menu(more, r));
                row.addView(more, Ui.lp(Ui.dp(this, 56), Ui.dp(this, 56)));
            }
            add(p, row, 8);
        }
        if (!editable && !list.isEmpty()) add(p, Ui.sub(this, getString(R.string.today_readonly)), 12);
        setScreen(topBar(getString(R.string.today_title), true), p, null, true);
    }

    private void menu(MaterialButton anchor, Models.CareRecord r) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, R.string.today_change_time);
        m.getMenu().add(0, 2, 1, R.string.delete);
        m.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) changeTime(r);
            else Ui.confirm(this, getString(R.string.today_delete_q, CareTypes.recordLabel(this, r), DateUtil.hm(r.ts)), () -> {
                db.deleteRecord(r.id);
                render();
            });
            return true;
        });
        m.show();
    }

    /** 用滾輪選時間（Holo 樣式的 TimePicker 為滾輪）。 */
    private void changeTime(Models.CareRecord r) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(r.ts);
        TimePickerDialog d = new TimePickerDialog(this, android.R.style.Theme_Holo_Light_Dialog_NoActionBar, (v, h, min) -> {
            Calendar n = Calendar.getInstance();
            n.setTimeInMillis(r.ts);
            n.set(Calendar.HOUR_OF_DAY, h);
            n.set(Calendar.MINUTE, min);
            if (n.getTimeInMillis() > System.currentTimeMillis()) {
                Toast.makeText(this, R.string.today_future, Toast.LENGTH_SHORT).show();
                return;
            }
            db.updateRecordTime(r.id, n.getTimeInMillis());
            render();
        }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true);
        d.show();
    }

    private void play(String path) {
        stopPlayer();
        try {
            player = new MediaPlayer();
            player.setDataSource(path);
            player.prepare();
            player.start();
        } catch (Exception e) {
            Toast.makeText(this, R.string.memo_play_fail, Toast.LENGTH_SHORT).show();
        }
    }

    private void stopPlayer() {
        if (player != null) {
            player.release();
            player = null;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopPlayer();
    }
}
