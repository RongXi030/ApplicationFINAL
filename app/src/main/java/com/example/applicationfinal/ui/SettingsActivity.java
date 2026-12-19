package com.example.applicationfinal.ui;

import android.app.TimePickerDialog;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.CareTypes;
import com.example.applicationfinal.data.Models;
import com.example.applicationfinal.logic.Fatigue;
import com.example.applicationfinal.data.Prefs;
import com.example.applicationfinal.notify.Alarms;
import com.example.applicationfinal.sync.Sync;
import com.example.applicationfinal.util.DateUtil;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.io.File;
import java.util.List;

/** S16 設定（M13）。 */
public class SettingsActivity extends BaseActivity {

    @Override
    protected void render() {
        LinearLayout p = page();
        boolean cg = me.isCaregiver();

        add(p, Ui.sub(this, getString(R.string.set_me, me.nickname,
                cg ? getString(R.string.role_caregiver) : getString(R.string.role_family_short))), 4);
        Sync sync = Sync.get(this);
        add(p, Ui.text(this, sync.connected() ? "☁️ " + getString(R.string.sync_on)
                : sync.enabled() ? "⏳ " + getString(R.string.sync_pending) : "📱 " + getString(R.string.sync_off),
                17, sync.connected() ? Ui.PRIMARY : Ui.SUB, true), 4);

        // 語言
        section(p, "🌐 " + getString(R.string.language));
        add(p, toggle(new String[]{"中文", "Tiếng Việt"}, "vi".equals(lang()) ? 1 : 0, i -> {
            db.setUserLang(me.id, i == 1 ? "vi" : "zh");
            restartApp();
        }), 6);

        // 字體大小
        section(p, "🔠 " + getString(R.string.set_font));
        add(p, toggle(getResources().getStringArray(R.array.font_sizes), Prefs.font(this), i -> {
            Prefs.setFont(this, i);
            restartApp();
        }), 6);

        if (cg) {
            // 夜間模式時段
            section(p, "🌙 " + getString(R.string.set_night));
            LinearLayout nr = Ui.hbox(this);
            nr.addView(Ui.secondary(this, DateUtil.hm(Prefs.nightStart(this)), v -> pickTime(true)), Ui.weight(1));
            TextView dash = Ui.body(this, "  –  ");
            nr.addView(dash);
            nr.addView(Ui.secondary(this, DateUtil.hm(Prefs.nightEnd(this)), v -> pickTime(false)), Ui.weight(1));
            add(p, nr, 6);

            // 每日例行設定（首頁進度格與計時卡）
            section(p, "🗓️ " + getString(R.string.routine_title));
            add(p, Ui.sub(this, getString(R.string.routine_entry_hint)), 2);
            add(p, Ui.secondary(this, getString(R.string.routine_title) + " ›", v -> startActivity(new Intent(this, RoutineActivity.class))), 6);

            // 各項目單日上限：選項目後用加減按鈕設定（FR-05-2）
            section(p, "🔒 " + getString(R.string.set_limit));
            add(p, Ui.sub(this, getString(R.string.set_limit_hint)), 2);
            add(p, Ui.secondary(this, CareTypes.emoji(limitItem) + " " + CareTypes.label(this, limitItem) + "  ▾", v -> pickLimitItem()), 6);
            LinearLayout lr = Ui.hbox(this);
            lr.setGravity(Gravity.CENTER);
            int cur = Prefs.itemLimit(this, limitItem);
            lr.addView(Ui.secondary(this, "－", v -> {
                Prefs.setItemLimit(this, limitItem, Math.max(0, cur - 1));
                render();
            }), Ui.lp(Ui.dp(this, 72), Ui.dp(this, 56)));
            TextView lim = Ui.text(this, cur == 0 ? getString(R.string.set_limit_off) : getString(R.string.set_limit_value, cur), 22, Ui.TEXT, true);
            lim.setGravity(Gravity.CENTER);
            lr.addView(lim, Ui.weight(1));
            lr.addView(Ui.secondary(this, "＋", v -> {
                Prefs.setItemLimit(this, limitItem, Math.min(99, cur + 1));
                render();
            }), Ui.lp(Ui.dp(this, 72), Ui.dp(this, 56)));
            add(p, lr, 6);

            MaterialSwitch fat = sw("🔒 " + getString(R.string.set_fatigue), Prefs.fatigueOn(this));
            fat.setOnCheckedChangeListener((b, on) -> Prefs.setFatigueOn(this, on));
            add(p, fat, 12);

            // 私人區上鎖
            MaterialSwitch lock = sw("🔒 " + getString(R.string.set_lock), Prefs.lockOn(this));
            lock.setOnCheckedChangeListener((b, on) -> {
                if (on) {
                    b.setChecked(false);
                    PrivateLock.setupPin(this, this::render);
                } else {
                    b.setChecked(true);
                    PrivateLock.prompt(this, () -> {
                        Prefs.setLock(this, false, "");
                        Prefs.setBio(this, false);
                        render();
                    });
                }
            });
            add(p, lock, 4);
            if (Prefs.lockOn(this)) {
                MaterialSwitch bio = sw("👆 " + getString(R.string.set_bio), Prefs.bioOn(this));
                bio.setOnCheckedChangeListener((b, on) -> Prefs.setBio(this, on));
                add(p, bio, 4);
            }

            // 長輩稱呼
            section(p, "👵 " + getString(R.string.set_elder));
            add(p, Ui.secondary(this, db.group().elder + "　✏️", v -> editElder()), 6);

            add(p, Ui.secondary(this, "📒 " + getString(R.string.notes_title), v -> startActivity(new Intent(this, HandoverActivity.class))), 12);
            add(p, Ui.secondary(this, "👥 " + getString(R.string.group_title), v -> startActivity(new Intent(this, GroupActivity.class))), 8);
        }

        // 通知
        section(p, "🔔 " + getString(R.string.set_notif));
        add(p, notifSwitch(getString(R.string.set_notif_weekly), Prefs.N_WEEKLY), 4);
        if (cg) add(p, notifSwitch(getString(R.string.set_notif_claim), Prefs.N_CLAIM), 4);
        add(p, notifSwitch(getString(R.string.set_notif_schedule), Prefs.N_SCHEDULE), 4);

        // 示範用：切換使用者
        if (!sync.connected() || cg) section(p, "🧪 " + getString(R.string.demo_title));
        if (!sync.connected()) {
            // 單機示範版才能切換身分；雲端模式每個人用自己的手機
            add(p, Ui.sub(this, getString(R.string.demo_note)), 2);
            add(p, Ui.secondary(this, getString(R.string.demo_switch), v -> switchUser()), 6);
        }
        if (cg) add(p, Ui.secondary(this, getString(R.string.demo_sample), v -> sampleData()), 8);

        add(p, Ui.divider(this), 24);
        TextView leave = Ui.flat(this, getString(cg ? R.string.set_leave_cg : R.string.set_leave_fam), v -> leave());
        leave.setTextColor(Ui.DANGER);
        add(p, leave, 12);
        add(p, Ui.sub(this, getString(R.string.set_version)), 12);

        setScreen(topBar(getString(R.string.nav_settings), false), p, NAV_SETTINGS, true);
    }

    private String limitItem = CareTypes.DIAPER;

    private void pickLimitItem() {
        String[] items = Fatigue.LIMIT_ITEMS;
        String[] names = new String[items.length];
        for (int i = 0; i < items.length; i++) {
            int v = Prefs.itemLimit(this, items[i]);
            names[i] = CareTypes.emoji(items[i]) + " " + CareTypes.label(this, items[i]) + "（"
                    + (v == 0 ? getString(R.string.set_limit_off) : getString(R.string.set_limit_value, v)) + "）";
        }
        new MaterialAlertDialogBuilder(this).setTitle(R.string.set_limit)
                .setItems(names, (d, which) -> {
                    limitItem = items[which];
                    render();
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void section(LinearLayout p, String title) {
        add(p, Ui.h2(this, title), 22);
    }

    interface IntCb { void on(int i); }

    private View toggle(String[] labels, int checked, IntCb cb) {
        MaterialButtonToggleGroup tg = new MaterialButtonToggleGroup(this);
        tg.setSingleSelection(true);
        tg.setSelectionRequired(true);
        for (int i = 0; i < labels.length; i++) {
            MaterialButton b = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            b.setId(300 + i);
            b.setText(labels[i]);
            b.setTextSize(18);
            b.setMinHeight(Ui.dp(this, 56));
            b.setCheckable(true);
            b.setPadding(0, 0, 0, 0);
            tg.addView(b, Ui.weight(1));
        }
        tg.check(300 + checked);
        tg.addOnButtonCheckedListener((g, id, on) -> {
            if (on && id - 300 != checked) cb.on(id - 300);
        });
        return tg;
    }

    private MaterialSwitch sw(String label, boolean on) {
        MaterialSwitch s = new MaterialSwitch(this);
        s.setText(label);
        s.setTextSize(19);
        s.setChecked(on);
        s.setMinHeight(Ui.dp(this, 56));
        return s;
    }

    private View notifSwitch(String label, String kind) {
        MaterialSwitch s = sw(label, Prefs.notif(this, me.id, kind));
        s.setOnCheckedChangeListener((b, on) -> Prefs.setNotif(this, me.id, kind, on));
        return s;
    }

    private void pickTime(boolean start) {
        int cur = start ? Prefs.nightStart(this) : Prefs.nightEnd(this);
        new TimePickerDialog(this, android.R.style.Theme_Holo_Light_Dialog_NoActionBar, (v, h, m) -> {
            int val = h * 60 + m;
            if (start) Prefs.setNight(this, val, Prefs.nightEnd(this));
            else Prefs.setNight(this, Prefs.nightStart(this), val);
            render();
        }, cur / 60, cur % 60, true).show();
    }

    private void editElder() {
        NamePicker np = new NamePicker(this, getResources().getStringArray(R.array.elder_names), getString(R.string.role_custom_hint), -1);
        np.setValue(db.group().elder);
        np.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), 0);
        new MaterialAlertDialogBuilder(this).setTitle(R.string.set_elder).setView(np)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String v = np.value();
                    if (!v.isEmpty()) db.setElder(v);
                    render();
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    /** 示範版：所有成員在同一支手機，可切換身分看看家人端畫面。 */
    private void switchUser() {
        List<Models.User> users = db.users();
        String[] names = new String[users.size() + 1];
        for (int i = 0; i < users.size(); i++) {
            Models.User u = users.get(i);
            names[i] = (u.isCaregiver() ? "🧡 " : "👤 ") + u.nickname + (u.id == me.id ? "（" + getString(R.string.demo_current) + "）" : "");
        }
        names[users.size()] = "➕ " + getString(R.string.demo_join);
        new MaterialAlertDialogBuilder(this).setTitle(R.string.demo_switch)
                .setItems(names, (d, which) -> {
                    if (which == users.size()) {
                        startActivity(new Intent(this, RoleActivity.class));
                        return;
                    }
                    PrivateLock.lockNow();
                    Prefs.setCurrentUser(this, users.get(which).id);
                    Sync.get(this).listenNotifs();
                    restartApp();
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    /** 示範版：產生過去兩週的範例紀錄，方便展示週報與疲勞提醒。 */
    private void sampleData() {
        Ui.confirm(this, getString(R.string.demo_sample_q), () -> {
            java.util.Random r = new java.util.Random(7);
            long today = DateUtil.dayStart(System.currentTimeMillis());
            for (int day = 14; day >= 1; day--) {
                long d = DateUtil.addDays(today, -day);
                int[][] plan = {{7, 0}, {12, 0}, {18, 0}}; // 三餐時段
                for (int[] pl : plan) {
                    db.addRecord("feed", null, d + (pl[0] * 60 + r.nextInt(30)) * 60_000L, me.id, null);
                    db.addRecord("med", null, d + (pl[0] * 60 + 30 + r.nextInt(20)) * 60_000L, me.id, null);
                }
                for (int k = 0; k < 5 + r.nextInt(3); k++) db.addRecord("diaper", null, d + (6 + k * 3) * DateUtil.HOUR + r.nextInt(50) * 60_000L, me.id, null);
                for (int k = 0; k < 4 + r.nextInt(3); k++) db.addRecord("turn", null, d + (8 + k * 3) * DateUtil.HOUR + r.nextInt(50) * 60_000L, me.id, null);
                if (day % 2 == 0) db.addRecord("bath", null, d + 20 * DateUtil.HOUR, me.id, null);
                if (day == 9) db.addRecord("clinic", null, d + 10 * DateUtil.HOUR, me.id, null);
                if (day % 3 == 0) db.addRecord("other", "rehab", d + 15 * DateUtil.HOUR, me.id, null);
                // 半夜起來：最近 8 晚每晚 2–3 次
                int nights = day <= 8 ? 2 + r.nextInt(2) : r.nextInt(2);
                for (int k = 0; k < nights; k++) db.addRecord("night", null, DateUtil.addDays(d, 1) + (1 + k) * DateUtil.HOUR + r.nextInt(40) * 60_000L, me.id, null);
            }
            Prefs.setDismissedUntil(this, "night", 0);
            Toast.makeText(this, R.string.demo_sample_done, Toast.LENGTH_SHORT).show();
        });
    }

    private void leave() {
        if (me.isCaregiver()) {
            Ui.confirm(this, getString(R.string.set_leave_cg_q), () -> Sync.get(this).deleteGroup(() -> {
                String l = lang();
                db.wipeLocal();
                Prefs.clearAll(this);
                Prefs.setLang(this, 0, l);
                deleteDir(new File(getFilesDir(), "memos"));
                Alarms.scheduleWeekly(this);
                restartApp();
            }));
        } else {
            Ui.confirm(this, getString(R.string.set_leave_fam_q), () -> {
                if (Sync.get(this).connected()) {
                    // 雲端：放掉認領、刪除自己的成員資料，這支手機回到開始畫面
                    for (Models.Slot s : db.slotsFrom(DateUtil.iso(System.currentTimeMillis()))) {
                        if (s.claimerId == me.id) db.claimSlot(s.id, 0);
                    }
                    Sync.get(this).leave(me.id);
                    String l = lang();
                    db.wipeLocal();
                    Prefs.clearAll(this);
                    Prefs.setLang(this, 0, l);
                    restartApp();
                    return;
                }
                db.removeUser(me.id);
                // 示範版：家人離開後回到照顧者身分
                Prefs.setCurrentUser(this, db.group().caregiverId);
                restartApp();
            });
        }
    }

    private static void deleteDir(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteDir(k);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
