package com.example.applicationfinal.ui;

import android.app.Activity;
import android.content.Intent;
import android.provider.CalendarContract;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.Db;
import com.example.applicationfinal.data.Models;
import com.example.applicationfinal.data.Prefs;
import com.example.applicationfinal.logic.SlotUtil;
import com.example.applicationfinal.notify.Alarms;
import com.example.applicationfinal.notify.Notifier;
import com.example.applicationfinal.sync.Sync;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/** S12 時段詳情：認領、取消認領、交接筆記、加入行事曆、再提醒群組、刪除。 */
public class SlotDetailActivity extends BaseActivity {

    @Override
    protected void render() {
        Models.Slot s = db.slot(getIntent().getLongExtra("slot", 0));
        if (s == null) {
            finish();
            return;
        }
        LinearLayout p = page();
        LinearLayout head = Ui.vbox(this);
        head.addView(Ui.text(this, SlotUtil.title(this, s), 26, Ui.TEXT, true));
        head.addView(Ui.sub(this, String.format(java.util.Locale.US, "%02d:00 – %02d:00", SlotUtil.startHour(s.period), SlotUtil.endHour(s.period))
                + (s.series > 0 ? "　🔁 " + getString(R.string.slot_weekly) : "")));
        TextView st = Ui.text(this, SlotUtil.statusText(this, db, s), 22, s.isClaimed() ? 0xFF2E7D4F : Ui.SUB, true);
        st.setPadding(0, Ui.dp(this, 10), 0, 0);
        head.addView(st);
        LinearLayout box = Ui.vbox(this);
        box.addView(head);
        add(p, Ui.cardWith(this, ScheduleActivity.slotColor(s), box), 8);

        boolean past = SlotUtil.isPast(s);

        if (!me.isCaregiver()) {
            if (!s.isClaimed() && !past) {
                add(p, Ui.primary(this, "🙋 " + getString(R.string.slot_claim), v -> claim(this, db, me, s.id, this::render)), 20);
            } else if (s.claimerId == me.id && !past) {
                if (SlotUtil.canCancel(s)) {
                    add(p, Ui.secondary(this, getString(R.string.slot_cancel_claim), v -> Ui.confirm(this, getString(R.string.slot_cancel_q), () -> {
                        db.claimSlot(s.id, 0);
                        Alarms.cancelDayBefore(this, s.id);
                        Notifier.toUser(this, db.group().caregiverId, Prefs.N_CLAIM,
                                lc -> lc.getString(R.string.notif_cancel, SlotUtil.title(lc, s)));
                        render();
                    })), 20);
                } else {
                    add(p, Ui.sub(this, getString(R.string.slot_cancel_locked)), 20);
                }
            }
        }

        if (s.withNotes || !db.notes().isEmpty()) {
            add(p, Ui.secondary(this, "📒 " + getString(R.string.slot_view_notes), v -> startActivity(new Intent(this, HandoverActivity.class))), 12);
        }
        if (!past) {
            add(p, Ui.secondary(this, "🗓️ " + getString(R.string.slot_add_calendar), v -> addToCalendar(s)), 12);
        }

        if (me.isCaregiver()) {
            if (SlotUtil.canRemind(s)) {
                add(p, Ui.primary(this, "🔔 " + getString(R.string.slot_remind), v -> Ui.confirm(this, getString(R.string.slot_remind_q), () -> {
                    db.setReminded(s.id);
                    Notifier.toFamily(this, Prefs.N_SCHEDULE, lc -> lc.getString(R.string.notif_remind, SlotUtil.title(lc, s)));
                    Toast.makeText(this, R.string.slot_reminded, Toast.LENGTH_SHORT).show();
                    render();
                })), 20);
            } else if (s.reminded && !s.isClaimed()) {
                add(p, Ui.sub(this, getString(R.string.slot_already_reminded)), 20);
            }
        }
        // 刪除時段：照顧者，右上角（S12）
        View[] actions = new View[0];
        if (me.isCaregiver()) {
            TextView del = Ui.flat(this, "🗑️ " + getString(R.string.delete), v -> delete(s));
            del.setTextColor(Ui.DANGER);
            del.setContentDescription(getString(R.string.slot_delete));
            actions = new View[]{del};
        }
        setScreen(topBar(getString(R.string.slot_title), true, actions), p, null, true);
    }

    /** 家人一鍵認領（S11、S12 共用）。 */
    static void claim(Activity a, Db db, Models.User me, long slotId, Runnable after) {
        Models.Slot cur = db.slot(slotId);
        if (cur == null || cur.isClaimed()) {
            Toast.makeText(a, R.string.slot_taken, Toast.LENGTH_SHORT).show();
            after.run();
            return;
        }
        // 雲端模式用交易確認沒有別人同時認領
        Sync.get(a).claim(slotId, me.id, result -> {
            if (result == Sync.OK) {
                Models.Slot s = db.slot(slotId);
                Alarms.scheduleDayBefore(a, s);
                Notifier.toUser(a, db.group().caregiverId, Prefs.N_CLAIM,
                        lc -> lc.getString(R.string.notif_claimed, me.nickname, SlotUtil.title(lc, s)));
                Toast.makeText(a, R.string.slot_claimed_toast, Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(a, result == Sync.TAKEN ? R.string.slot_taken : R.string.need_network, Toast.LENGTH_SHORT).show();
            }
            if (!a.isFinishing()) after.run();
        });
    }

    private void addToCalendar(Models.Slot s) {
        Intent i = new Intent(Intent.ACTION_INSERT)
                .setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, SlotUtil.start(s))
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, SlotUtil.end(s))
                .putExtra(CalendarContract.Events.TITLE, getString(R.string.cal_title, db.group().elder));
        try {
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, R.string.cal_fail, Toast.LENGTH_SHORT).show();
        }
    }

    private void delete(Models.Slot s) {
        if (s.series > 0) {
            String[] opts = {getString(R.string.slot_delete_one), getString(R.string.slot_delete_future)};
            new MaterialAlertDialogBuilder(this).setTitle(R.string.slot_delete)
                    .setItems(opts, (d, which) -> {
                        if (which == 0) deleteOne(s);
                        else {
                            List<Models.Slot> gone = db.deleteSeriesFrom(s.series, s.date);
                            for (Models.Slot g : gone) notifyDeleted(g);
                            finish();
                        }
                    })
                    .setNegativeButton(R.string.cancel, null).show();
        } else {
            Ui.confirm(this, getString(R.string.slot_delete_q), () -> deleteOne(s));
        }
    }

    private void deleteOne(Models.Slot s) {
        db.deleteSlot(s.id);
        notifyDeleted(s);
        finish();
    }

    private void notifyDeleted(Models.Slot s) {
        if (!s.isClaimed() || SlotUtil.isPast(s)) return;
        Alarms.cancelDayBefore(this, s.id);
        Notifier.toUser(this, s.claimerId, Prefs.N_SCHEDULE, lc -> lc.getString(R.string.notif_slot_deleted, SlotUtil.title(lc, s)));
    }
}
