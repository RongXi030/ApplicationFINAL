package com.example.applicationfinal.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.applicationfinal.MainActivity;
import com.example.applicationfinal.R;
import com.example.applicationfinal.data.Db;
import com.example.applicationfinal.data.Models;
import com.example.applicationfinal.data.Prefs;
import com.example.applicationfinal.sync.Sync;
import com.example.applicationfinal.util.Lang;
import com.example.applicationfinal.util.Tts;

/** 所有畫面的共用基底：語言／字級、底部導覽列、頂部列。 */
public abstract class BaseActivity extends AppCompatActivity {

    public static final String NAV_HOME = "home", NAV_WEEK = "week", NAV_SCHEDULE = "schedule",
            NAV_HELPER = "helper", NAV_SETTINGS = "settings", NAV_FHOME = "fhome", NAV_NOTES = "notes";

    protected Db db;
    protected Models.User me;
    protected FrameLayout root;

    /** 需要登入使用者的畫面回傳 true（語言／角色選擇畫面為 false）。 */
    protected boolean needsUser() { return true; }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Lang.wrap(base, Prefs.lang(base), Prefs.fontScale(Prefs.font(base))));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        db = Db.get(this);
        me = db.currentUser();
        if (needsUser() && (me == null || db.group() == null)) {
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
            return;
        }
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        setContentView(root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isFinishing()) return;
        me = db.currentUser();
        if (needsUser() && me == null) return;
        Sync.get(this).addChangeListener(remoteChange);
        render();
    }

    @Override
    protected void onPause() {
        super.onPause();
        Tts.stop();
        Sync.get(this).removeChangeListener(remoteChange);
    }

    /** 雲端資料有變動：重畫畫面；若自己已被移出群組，回到開始畫面。 */
    private final Runnable remoteChange = () -> {
        if (isFinishing() || isDestroyed()) return;
        if (needsUser() && (db.currentUser() == null || db.group() == null)) {
            restartApp();
            return;
        }
        me = db.currentUser();
        if (!needsUser() || me != null) render();
    };

    /** 重新建立畫面內容（onResume 與資料變動後呼叫）。 */
    protected abstract void render();

    /**
     * 放上畫面：頂部列＋可捲動內容＋底部導覽列。
     * @param nav 目前所在分頁；null 表示不顯示導覽列（子畫面）。
     */
    protected void setScreen(View top, View content, String nav, boolean scroll) {
        root.removeAllViews();
        LinearLayout col = Ui.vbox(this);
        if (top != null) col.addView(top, Ui.matchWrap());
        View body = content;
        if (scroll) {
            ScrollView sv = new ScrollView(this);
            sv.setFillViewport(true);
            sv.addView(content);
            body = sv;
        }
        col.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        if (nav != null) col.addView(bottomNav(nav), Ui.matchWrap());
        root.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /** 內容容器（有標準內距）。 */
    protected LinearLayout page() {
        LinearLayout l = Ui.vbox(this);
        int p = Ui.dp(this, 16);
        l.setPadding(p, p / 2, p, p * 2);
        return l;
    }

    /** 加入一個元件並在上方留間距。 */
    protected void add(LinearLayout parent, View v, int topGapDp) {
        // 已自訂高度的元件（分隔線、間距）保留原本的高度
        LinearLayout.LayoutParams p = v.getLayoutParams() instanceof LinearLayout.LayoutParams
                ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, v.getLayoutParams().height)
                : Ui.matchWrap();
        p.topMargin = Ui.dp(this, topGapDp);
        parent.addView(v, p);
    }

    protected View topBar(CharSequence title, boolean back, View... actions) {
        // 家人端導覽列沒有「首頁」格（規格 6.1：週報｜班表｜交接筆記｜設定），分頁畫面左上角提供返回家人首頁
        boolean toFamilyHome = !back && me != null && !me.isCaregiver() && !(this instanceof FamilyHomeActivity);
        LinearLayout bar = Ui.hbox(this);
        bar.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 4));
        bar.setMinimumHeight(Ui.dp(this, 60));
        if (back || toFamilyHome) {
            TextView b = Ui.flat(this, "←", v -> {
                if (toFamilyHome && isTaskRoot()) startActivity(new Intent(this, FamilyHomeActivity.class));
                finish();
            });
            b.setTextSize(26);
            b.setContentDescription(getString(R.string.back));
            bar.addView(b, Ui.lp(Ui.dp(this, 56), Ui.dp(this, 56)));
        } else {
            bar.addView(Ui.gap(this, 1), Ui.lp(Ui.dp(this, 8), 1));
        }
        TextView t = Ui.h1(this, title);
        bar.addView(t, Ui.weight(1));
        for (View a : actions) bar.addView(a);
        return bar;
    }

    private View bottomNav(String current) {
        LinearLayout nav = Ui.hbox(this);
        nav.setBackgroundColor(Ui.WHITE);
        nav.setElevation(Ui.dp(this, 8));
        String[][] items;
        if (me.isCaregiver()) {
            items = new String[][]{
                    {NAV_HOME, "📝", getString(R.string.nav_record)},
                    {NAV_WEEK, "📊", getString(R.string.nav_week)},
                    {NAV_SCHEDULE, "📅", getString(R.string.nav_schedule)},
                    {NAV_HELPER, "🔒", getString(R.string.nav_helper)},
                    {NAV_SETTINGS, "⚙️", getString(R.string.nav_settings)}};
        } else {
            items = new String[][]{
                    {NAV_WEEK, "📊", getString(R.string.nav_week)},
                    {NAV_SCHEDULE, "📅", getString(R.string.nav_schedule)},
                    {NAV_NOTES, "📒", getString(R.string.nav_notes)},
                    {NAV_SETTINGS, "⚙️", getString(R.string.nav_settings)}};
        }
        for (String[] it : items) {
            LinearLayout cell = Ui.vbox(this);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            cell.setMinimumHeight(Ui.dp(this, 64));
            boolean on = it[0].equals(current);
            TextView icon = Ui.text(this, it[1], 22, Ui.TEXT, false);
            icon.setGravity(Gravity.CENTER);
            TextView label = Ui.text(this, it[2], 18, on ? Ui.PRIMARY : Ui.SUB, on);
            label.setGravity(Gravity.CENTER);
            label.setMaxLines(1);
            cell.addView(icon);
            cell.addView(label);
            if (on) cell.setBackground(Ui.rounded(Ui.PRIMARY_LIGHT, Ui.dp(this, 14)));
            cell.setContentDescription(it[2]);
            cell.setOnClickListener(v -> goTab(it[0], current));
            nav.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        return nav;
    }

    private void goTab(String target, String current) {
        if (target.equals(current)) return;
        Class<?> cls;
        switch (target) {
            case NAV_WEEK: cls = WeeklyActivity.class; break;
            case NAV_SCHEDULE: cls = ScheduleActivity.class; break;
            case NAV_HELPER: cls = HelperActivity.class; break;
            case NAV_SETTINGS: cls = SettingsActivity.class; break;
            case NAV_NOTES: cls = HandoverActivity.class; break;
            case NAV_FHOME: cls = FamilyHomeActivity.class; break;
            default: cls = HomeActivity.class; break;
        }
        boolean toHome = NAV_HOME.equals(target) || NAV_FHOME.equals(target);
        boolean fromHome = NAV_HOME.equals(current) || NAV_FHOME.equals(current);
        if (!toHome) {
            startActivity(new Intent(this, cls).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION));
        }
        if (!fromHome) finish();
        overridePendingTransition(0, 0);
    }

    /** 重新啟動整個 App（切換語言、使用者後）。 */
    protected void restartApp() {
        startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    protected String lang() { return Prefs.lang(this); }

    protected void speak(String text) { Tts.speak(this, text, lang()); }

    protected static TextView bold(TextView t) {
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
}
