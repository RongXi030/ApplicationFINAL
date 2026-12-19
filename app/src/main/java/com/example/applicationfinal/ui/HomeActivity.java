package com.example.applicationfinal.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.CareTypes;
import com.example.applicationfinal.data.Prefs;
import com.example.applicationfinal.logic.Fatigue;
import com.example.applicationfinal.logic.Routine;
import com.example.applicationfinal.notify.Notifier;
import com.example.applicationfinal.util.DateUtil;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.io.File;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** S03 照顧者首頁（一鍵紀錄）／S04 夜間模式／S05 其他選單／S13 疲勞提醒卡。 */
public class HomeActivity extends BaseActivity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean lastNight;
    private boolean showMore;

    // 撤銷提示條
    private long undoId;
    private String undoText;
    private int undoLeft;
    private View undoBar;

    // 語音備註
    private MediaRecorder recorder;
    private File memoFile;
    private long memoStart;
    private String pendingMemo;

    // 今日進度
    private Routine routine;
    private String lastSig;
    private final List<Runnable> timerUpdaters = new ArrayList<>();

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (isNightNow() != lastNight) render();
            else if (!lastNight && routine != null) {
                long now = System.currentTimeMillis();
                // 時段結束、計時超過間隔時才重畫；其餘只更新「距上次多久」的文字
                if (!TodayProgress.signature(routine, TodayProgress.compute(db, routine, now), db, now).equals(lastSig)) render();
                else for (Runnable r : timerUpdaters) r.run();
            }
            handler.postDelayed(this, 30_000);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        if (isFinishing()) return;
        handler.postDelayed(tick, 30_000);
        askNotificationPermission();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    private boolean isNightNow() {
        return DateUtil.inRange(DateUtil.minutesOfDay(System.currentTimeMillis()), Prefs.nightStart(this), Prefs.nightEnd(this));
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void render() {
        lastNight = isNightNow();
        if (lastNight) renderNight();
        else renderDay();
        if (undoLeft > 0) showUndoBar();
    }

    // ───────────── S03 日間 ─────────────

    private void renderDay() {
        long now = System.currentTimeMillis();
        routine = Routine.parse(db.routineJson());
        timerUpdaters.clear();

        // 頂部列：日期、長輩稱呼、群組入口
        LinearLayout top = Ui.hbox(this);
        top.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 4));
        String[] wk = getResources().getStringArray(R.array.weekdays_short);
        top.addView(Ui.text(this, DateUtil.md(now) + "（" + wk[DateUtil.dayIndexInWeek(now)] + "）" + db.group().elder, 22, Ui.TEXT, true), Ui.weight(1));
        MaterialButton members = Ui.flat(this, getString(R.string.home_group), v -> startActivity(new Intent(this, GroupActivity.class)));
        members.setTextSize(20);
        top.addView(members, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 56)));

        LinearLayout p = page();
        View fatigue = fatigueCard(false);
        if (fatigue != null) add(p, fatigue, 4);

        // 半夜起來：最上方整列，白天顯示昨晚幾次（FR-01-4）
        add(p, nightBanner(), 8);

        // 今日進度格（定時項目）
        Routine.Cell[][] g = TodayProgress.compute(db, routine, now);
        lastSig = TodayProgress.signature(routine, g, db, now);
        add(p, TodayProgress.grid(this, routine, g, false, this::onCell, (item, v) -> record(item, null, v)), 12);

        // 計時卡（不定時項目）
        LinearLayout timers = Ui.hbox(this);
        for (int i = 0; i < Routine.TIMERS.length; i++) {
            String t = Routine.TIMERS[i];
            MaterialCardView card = TodayProgress.timerCard(this, routine, t, false, v -> record(t, null, v));
            timerUpdaters.add((Runnable) card.getTag());
            timers.addView(card, Ui.withMargins(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1), this, i == 0 ? 0 : 6, 0, i == 0 ? 6 : 0, 0));
        }
        add(p, timers, 12);

        // 其他按鈕列：陪同就醫、其他
        LinearLayout others = Ui.hbox(this);
        String[] ot = {CareTypes.CLINIC, CareTypes.OTHER};
        for (int i = 0; i < ot.length; i++) {
            View b = careButton(ot[i], 72, Ui.WHITE, Ui.TEXT, 0, false);
            others.addView(b, Ui.withMargins(Ui.weight(1), this, i == 0 ? 0 : 6, 0, i == 0 ? 6 : 0, 0));
        }
        add(p, others, 12);

        MaterialButton all = Ui.flat(this, getString(R.string.home_see_all) + " ›", v -> startActivity(new Intent(this, TodayActivity.class)));
        all.setTextSize(19);
        add(p, all, 8);

        setScreen(top, p, NAV_HOME, true);
    }

    /** 白天的「半夜起來」橫幅：按一下記錄，下方顯示昨晚起來幾次。 */
    private View nightBanner() {
        MaterialCardView card = Ui.card(this, Ui.WHITE);
        card.setStrokeColor(0xFF2F6FD6);
        card.setStrokeWidth(Ui.dp(this, 3));
        LinearLayout in = Ui.vbox(this);
        in.setGravity(Gravity.CENTER);
        in.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        in.addView(centered(Ui.text(this, CareTypes.emoji(CareTypes.NIGHT) + " " + CareTypes.label(this, CareTypes.NIGHT), 26, Ui.TEXT, true)));
        String last = getString(R.string.home_last_night, lastNightCount());
        in.addView(centered(Ui.text(this, last, 18, Ui.SUB, false)));
        card.addView(in, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.setMinimumHeight(Ui.dp(this, 88));
        card.setContentDescription(CareTypes.label(this, CareTypes.NIGHT) + "，" + last);
        card.setOnClickListener(v -> record(CareTypes.NIGHT, null, v));
        return card;
    }

    /** 昨晚（昨天 12:00 到今天 12:00）半夜起來的次數。 */
    private int lastNightCount() {
        long y = DateUtil.addDays(DateUtil.dayStart(System.currentTimeMillis()), -1);
        return db.count(CareTypes.NIGHT, y + 12 * DateUtil.HOUR, DateUtil.addDays(y, 1) + 12 * DateUtil.HOUR);
    }

    /** 點進度格：未完成的格子記錄一次並放進這一格；已完成的格子展開「改時間」「撤銷」。 */
    private void onCell(String item, int slot, Routine.Cell cell, View v) {
        if (cell.state != Routine.DONE) {
            record(item, Routine.slotTag(slot), v);
            return;
        }
        PopupMenu m = new PopupMenu(this, v);
        m.getMenu().add(0, 1, 0, R.string.today_change_time);
        m.getMenu().add(0, 2, 1, R.string.prog_undo);
        m.setOnMenuItemClickListener(it -> {
            if (it.getItemId() == 1) changeTime(cell.record.id, cell.record.ts);
            else {
                db.deleteRecord(cell.record.id);
                Toast.makeText(this, R.string.home_undone, Toast.LENGTH_SHORT).show();
                render();
            }
            return true;
        });
        m.show();
    }

    private void changeTime(long id, long ts) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ts);
        new TimePickerDialog(this, android.R.style.Theme_Holo_Light_Dialog_NoActionBar, (tp, h, min) -> {
            Calendar n = Calendar.getInstance();
            n.setTimeInMillis(ts);
            n.set(Calendar.HOUR_OF_DAY, h);
            n.set(Calendar.MINUTE, min);
            if (n.getTimeInMillis() > System.currentTimeMillis()) {
                Toast.makeText(this, R.string.today_future, Toast.LENGTH_SHORT).show();
                return;
            }
            db.updateRecordTime(id, n.getTimeInMillis());
            render();
        }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show();
    }

    // ───────────── S04 夜間 ─────────────

    private void renderNight() {
        long today = DateUtil.dayStart(System.currentTimeMillis());
        LinearLayout col = Ui.vbox(this);
        col.setBackgroundColor(Ui.NIGHT_BG);
        int pad = Ui.dp(this, 12);
        // 底部預留撤銷提示條的空間，提示條出現時不會擋住拇指區的按鈕
        col.setPadding(pad, pad / 2, pad, Ui.dp(this, 100));

        LinearLayout top = Ui.hbox(this);
        TextView t = Ui.text(this, "🌙 " + getString(R.string.home_night_mode), 20, Ui.NIGHT_TEXT, true);
        top.addView(t, Ui.weight(1));
        TextView today2 = Ui.text(this, getString(R.string.home_today_count, db.count(today, DateUtil.addDays(today, 1))) + " ›", 18, 0xFFB8C4CE, false);
        today2.setOnClickListener(v -> startActivity(new Intent(this, TodayActivity.class)));
        today2.setPadding(Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12));
        top.addView(today2);
        col.addView(top, Ui.matchWrap());

        View fatigue = fatigueCard(true);
        if (fatigue != null) col.addView(fatigue, Ui.withMargins(Ui.matchWrap(), this, 0, 4, 0, 8));

        // 上半部：半夜起來（佔大面積）
        View night = careButton(CareTypes.NIGHT, 0, 0xFF2B3A4A, Ui.NIGHT_TEXT, nightCountTonight(), true);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        nlp.topMargin = Ui.dp(this, 8);
        col.addView(night, nlp);

        // 下半部：換尿布、翻身、餵藥＋更多（拇指可及）
        LinearLayout row = Ui.hbox(this);
        for (String q : CareTypes.NIGHT_QUICK) {
            View b = careButton(q, 120, Ui.NIGHT_CARD, Ui.WHITE, db.count(q, today, DateUtil.addDays(today, 1)), true);
            row.addView(b, Ui.withMargins(new LinearLayout.LayoutParams(0, Ui.dp(this, 120), 1), this, 4, 0, 4, 0));
        }
        MaterialCardView more = nightTile("⋯", getString(showMore ? R.string.home_less : R.string.home_more), v -> {
            showMore = !showMore;
            render();
        });
        row.addView(more, Ui.withMargins(new LinearLayout.LayoutParams(0, Ui.dp(this, 120), 0.8f), this, 4, 0, 4, 0));
        col.addView(row, Ui.withMargins(Ui.matchWrap(), this, 0, 12, 0, 0));

        if (showMore) {
            LinearLayout row2 = Ui.hbox(this);
            for (String m : new String[]{CareTypes.FEED, CareTypes.BATH, CareTypes.CLINIC, CareTypes.OTHER}) {
                View b = careButton(m, 96, Ui.NIGHT_CARD, Ui.WHITE, db.count(m, today, DateUtil.addDays(today, 1)), true);
                row2.addView(b, Ui.withMargins(new LinearLayout.LayoutParams(0, Ui.dp(this, 96), 1), this, 4, 0, 4, 0));
            }
            col.addView(row2, Ui.withMargins(Ui.matchWrap(), this, 0, 8, 0, 0));
        }
        setScreen(null, col, NAV_HOME, false);
    }

    private MaterialCardView nightTile(String icon, String label, View.OnClickListener l) {
        LinearLayout in = Ui.vbox(this);
        in.setGravity(Gravity.CENTER);
        in.addView(centered(Ui.text(this, icon, 30, Ui.WHITE, true)));
        in.addView(centered(Ui.text(this, label, 18, Ui.WHITE, false)));
        MaterialCardView c = Ui.card(this, Ui.NIGHT_CARD);
        c.setStrokeColor(0xFF334455);
        c.addView(in, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        c.setOnClickListener(l);
        return c;
    }

    private TextView centered(TextView t) {
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private int nightCountTonight() {
        long night = DateUtil.nightKey(System.currentTimeMillis());
        return db.count(CareTypes.NIGHT, night + 12 * DateUtil.HOUR, DateUtil.addDays(night, 1) + 12 * DateUtil.HOUR);
    }

    /** 一鍵紀錄大按鈕：圖示＋短字＋右上角今日次數（FR-07-4）。heightDp=0 表示由版面決定高度。 */
    private View careButton(String type, int heightDp, int bg, int fg, int count, boolean nightMode) {
        MaterialCardView card = Ui.card(this, bg);
        if (bg != Ui.WHITE) card.setStrokeColor(nightMode ? 0xFF334455 : bg);
        boolean big = CareTypes.NIGHT.equals(type);
        LinearLayout in = big && !nightMode ? Ui.hbox(this) : Ui.vbox(this);
        in.setGravity(Gravity.CENTER);
        TextView icon = Ui.text(this, CareTypes.emoji(type), big ? (nightMode ? 64 : 36) : 32, fg, false);
        icon.setGravity(Gravity.CENTER);
        TextView label = Ui.text(this, CareTypes.label(this, type), big ? (nightMode ? 34 : 26) : 21, fg, true);
        label.setGravity(Gravity.CENTER);
        in.addView(icon);
        if (big && !nightMode) label.setPadding(Ui.dp(this, 12), 0, 0, 0);
        in.addView(label);
        card.addView(in, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                heightDp == 0 ? ViewGroup.LayoutParams.MATCH_PARENT : Ui.dp(this, heightDp)));
        if (count > 0) {
            TextView badge = Ui.text(this, String.valueOf(count), 16, Ui.WHITE, true);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(Ui.rounded(Ui.ACCENT, Ui.dp(this, 14)));
            badge.setMinWidth(Ui.dp(this, 30));
            badge.setPadding(Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2));
            FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
            blp.setMargins(0, Ui.dp(this, 8), Ui.dp(this, 8), 0);
            card.addView(badge, blp);
        }
        card.setContentDescription(CareTypes.label(this, type));
        if (heightDp > 0) card.setMinimumHeight(Ui.dp(this, Math.max(72, heightDp)));
        card.setOnClickListener(v -> {
            if (CareTypes.OTHER.equals(type)) showOtherMenu();
            else record(type, null, v);
        });
        return card;
    }

    // ───────────── 紀錄與撤銷 ─────────────

    private void record(String type, String sub, View source) {
        long now = System.currentTimeMillis();
        String memo = pendingMemo;
        pendingMemo = null;
        undoId = db.addRecord(type, sub, now, me.id, memo);
        feedback(source);
        String label;
        if (CareTypes.NIGHT.equals(type)) label = getString(R.string.home_recorded_night, nightCountTonight());
        else if (isNightNow()) {
            // 夜間模式維持原設計：顯示今天第幾次
            long today = DateUtil.dayStart(now);
            label = getString(R.string.home_recorded, db.count(type, today, DateUtil.addDays(today, 1)));
        } else label = DateUtil.hm(now); // 首頁不顯示當日次數（FR-01-14）
        boolean otherSub = CareTypes.OTHER.equals(type) && sub != null;
        undoText = "✅ " + CareTypes.label(this, otherSub ? sub : type) + "　" + label;
        undoLeft = 10;
        checkFatigue();
        render();
    }

    @SuppressWarnings("deprecation")
    private void feedback(View v) {
        if (v != null) v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        Vibrator vib = getSystemService(Vibrator.class);
        if (vib != null && vib.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= 26) vib.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE));
            else vib.vibrate(60);
        }
    }

    /** 觸發疲勞提醒時，只推播給照顧者本人，內容不顯示細節（FR-05-3、NFR-10）。 */
    private void checkFatigue() {
        String kind = Fatigue.active(this);
        if (kind == null) return;
        long now = System.currentTimeMillis();
        if (now < Prefs.notifiedUntil(this, kind)) return;
        Prefs.setNotifiedUntil(this, kind, now + 3 * DateUtil.DAY);
        Notifier.privateReminder(this, me.id);
    }

    private final Runnable undoTick = new Runnable() {
        @Override
        public void run() {
            undoLeft--;
            if (undoLeft <= 0) {
                hideUndoBar();
                return;
            }
            showUndoBar();
        }
    };

    private void showUndoBar() {
        handler.removeCallbacks(undoTick);
        if (undoBar != null) root.removeView(undoBar);
        boolean night = lastNight;
        LinearLayout bar = Ui.hbox(this);
        bar.setBackground(Ui.rounded(night ? 0xFF3A4B5C : 0xFF263238, Ui.dp(this, 16)));
        bar.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        bar.setElevation(Ui.dp(this, 12));
        TextView msg = Ui.text(this, undoText, night ? 22 : 19, Ui.WHITE, true);
        bar.addView(msg, Ui.weight(1));
        MaterialButton undo = Ui.primary(this, getString(R.string.home_undo, undoLeft), v -> {
            db.deleteRecord(undoId);
            undoLeft = 0;
            hideUndoBar();
            Toast.makeText(this, R.string.home_undone, Toast.LENGTH_SHORT).show();
            render();
        });
        undo.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        if (night) {
            undo.setTextSize(22);
            undo.setMinHeight(Ui.dp(this, 64));
        }
        bar.addView(undo);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        lp.setMargins(Ui.dp(this, 12), 0, Ui.dp(this, 12), Ui.dp(this, 80));
        root.addView(bar, lp);
        undoBar = bar;
        handler.postDelayed(undoTick, 1000);
    }

    private void hideUndoBar() {
        handler.removeCallbacks(undoTick);
        if (undoBar != null) root.removeView(undoBar);
        undoBar = null;
    }

    // ───────────── S13 疲勞提醒卡 ─────────────

    private View fatigueCard(boolean night) {
        String kind = Fatigue.active(this);
        if (kind == null) return null;
        LinearLayout in = Ui.vbox(this);
        LinearLayout head = Ui.hbox(this);
        head.addView(Ui.text(this, "🔒 " + getString(R.string.private_only_you), 16, night ? 0xFFB8C4CE : Ui.SUB, false), Ui.weight(1));
        head.addView(Ui.flat(this, getString(R.string.fatigue_dismiss), v -> {
            Fatigue.dismiss(this, kind);
            render();
        }));
        in.addView(head);
        String msg = Fatigue.NIGHT.equals(kind) ? getString(R.string.fatigue_msg_night)
                : limitMsg();
        in.addView(Ui.text(this, msg, 20, night ? Ui.WHITE : Ui.TEXT, true));
        LinearLayout btns = Ui.hbox(this);
        btns.setPadding(0, Ui.dp(this, 10), 0, 0);
        MaterialButton call = Ui.primary(this, "📞 " + getString(R.string.call_1966), v -> HelperActivity.dial1966(this));
        call.setTextSize(18);
        call.setMaxLines(1);
        btns.addView(call, Ui.weight(1));
        View gap = Ui.gap(this, 1);
        btns.addView(gap, Ui.lp(Ui.dp(this, 10), 1));
        MaterialButton see = Ui.secondary(this, getString(R.string.fatigue_see_respite), v -> {
            Intent i = new Intent(this, ServiceDetailActivity.class).putExtra("service", 3);
            HelperActivity.openGuarded(this, i);
        });
        see.setTextSize(18);
        if (night) {
            see.setTextColor(0xFFB8E0D2);
            see.setStrokeColor(android.content.res.ColorStateList.valueOf(0xFFB8E0D2));
        }
        btns.addView(see, Ui.weight(1));
        in.addView(btns);
        return Ui.cardWith(this, night ? 0xFF3A2E22 : Ui.ACCENT_LIGHT, in);
    }

    private String limitMsg() {
        String item = Fatigue.overLimitItem(this);
        if (item == null) item = CareTypes.DIAPER;
        return getString(R.string.fatigue_msg_limit, CareTypes.label(this, item), Prefs.itemLimit(this, item));
    }

    // ───────────── S05 其他選單 ─────────────

    @SuppressLint("ClickableViewAccessibility")
    private void showOtherMenu() {
        BottomSheetDialog d = new BottomSheetDialog(this);
        LinearLayout p = Ui.vbox(this);
        int pad = Ui.dp(this, 16);
        p.setPadding(pad, pad, pad, pad);
        p.addView(Ui.h2(this, getString(R.string.other_title)));
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        for (String s : CareTypes.SUBS) {
            LinearLayout cell = Ui.vbox(this);
            cell.setGravity(Gravity.CENTER);
            cell.setMinimumHeight(Ui.dp(this, 96));
            cell.setBackground(Ui.rounded(Ui.PRIMARY_LIGHT, Ui.dp(this, 16)));
            cell.addView(centered(Ui.text(this, CareTypes.emoji(s), 30, Ui.TEXT, false)));
            cell.addView(centered(Ui.text(this, CareTypes.label(this, s), 19, Ui.TEXT, true)));
            cell.setOnClickListener(v -> {
                d.dismiss();
                record(CareTypes.OTHER, s, v);
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = 0;
            lp.setMargins(Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5));
            grid.addView(cell, lp);
        }
        p.addView(grid, Ui.withMargins(Ui.matchWrap(), this, 0, 8, 0, 8));

        TextView memoState = Ui.sub(this, getString(R.string.other_memo_hint));
        MaterialButton rec = Ui.secondary(this, "🎙️ " + getString(R.string.other_memo), null);
        rec.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                if (!startMemo()) return true;
                rec.setText("🔴 " + getString(R.string.other_memo_recording));
            } else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                int secs = stopMemo();
                rec.setText("🎙️ " + getString(R.string.other_memo));
                if (secs > 0) memoState.setText(getString(R.string.other_memo_done, secs));
            }
            return true;
        });
        p.addView(rec, Ui.matchWrap());
        p.addView(memoState);
        p.addView(Ui.flat(this, getString(R.string.cancel), v -> d.dismiss()), Ui.withMargins(Ui.matchWrap(), this, 0, 8, 0, 0));
        d.setOnDismissListener(x -> {
            // 取消（沒有選項目）時丟掉語音備註；選了項目時 record() 已經取走
            stopMemo();
            if (pendingMemo != null) {
                //noinspection ResultOfMethodCallIgnored
                new File(pendingMemo).delete();
                pendingMemo = null;
            }
        });
        d.setContentView(p);
        d.show();
    }

    private boolean startMemo() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, 2);
            return false;
        }
        try {
            File dir = new File(getFilesDir(), "memos");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            memoFile = new File(dir, "memo_" + System.currentTimeMillis() + ".m4a");
            recorder = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(this) : new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setOutputFile(memoFile.getAbsolutePath());
            recorder.prepare();
            recorder.start();
            memoStart = System.currentTimeMillis();
            return true;
        } catch (Exception e) {
            recorder = null;
            Toast.makeText(this, R.string.other_memo_fail, Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    /** 停止錄音並回傳秒數；太短（不到 1 秒）不保留。 */
    private int stopMemo() {
        if (recorder == null) return 0;
        int secs = (int) ((System.currentTimeMillis() - memoStart) / 1000);
        try {
            recorder.stop();
        } catch (Exception e) {
            secs = 0;
        }
        recorder.release();
        recorder = null;
        if (secs < 1) {
            //noinspection ResultOfMethodCallIgnored
            memoFile.delete();
            return 0;
        }
        pendingMemo = memoFile.getAbsolutePath();
        return secs;
    }
}
