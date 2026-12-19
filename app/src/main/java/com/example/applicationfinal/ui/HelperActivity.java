package com.example.applicationfinal.ui;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.applicationfinal.R;
import com.example.applicationfinal.data.Prefs;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * S14 私人長照小幫手（M06）。屬於私人區：只有照顧者看得到，
 * 瀏覽內容不寫入群組資料、不推播給家人（FR-06-4、NFR-09）。
 */
public class HelperActivity extends BaseActivity {

    private boolean autoPrompted;

    public static final String[] SERVICE_ICONS = {"🏠", "🚐", "🦽", "☕"};

    public static void dial1966(Activity a) {
        a.startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:1966")));
    }

    /** 從私人區外開啟私人區畫面時，先通過上鎖檢查。 */
    public static void openGuarded(Activity a, Intent i) {
        PrivateLock.prompt(a, () -> a.startActivity(i));
    }

    /** 私人區畫面頂部固定的「鎖頭＋只有你看得到」。 */
    static View privateBanner(BaseActivity a) {
        TextView t = Ui.text(a, "🔒 " + a.getString(R.string.private_only_you), 17, 0xFF6B4E16, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), Ui.dp(a, 8));
        t.setBackgroundColor(0xFFFFF4D6);
        return t;
    }

    @Override
    protected void render() {
        if (!me.isCaregiver()) {
            finish();
            return;
        }
        if (!PrivateLock.isUnlocked(this)) {
            renderLocked();
            return;
        }
        MaterialButton langBtn = Ui.flat(this, "vi".equals(lang()) ? "中文" : "VI", v -> {
            db.setUserLang(me.id, "vi".equals(lang()) ? "zh" : "vi");
            recreate();
        });
        LinearLayout top = Ui.vbox(this);
        top.addView(topBar(getString(R.string.helper_title), false, langBtn));
        top.addView(privateBanner(this));

        LinearLayout p = page();
        add(p, Ui.body(this, getString(R.string.helper_intro)), 8);

        add(p, Ui.primary(this, "🧭 " + getString(R.string.helper_quiz), v -> quiz()), 16);

        String[] names = getResources().getStringArray(R.array.service_names);
        String[] shorts = getResources().getStringArray(R.array.service_short);
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            LinearLayout in = Ui.vbox(this);
            LinearLayout head = Ui.hbox(this);
            head.addView(Ui.text(this, SERVICE_ICONS[i] + "  " + names[i], 21, Ui.TEXT, true), Ui.weight(1));
            head.addView(Ui.speaker(this, v -> speak(names[idx] + "。" + shorts[idx])));
            in.addView(head);
            in.addView(Ui.body(this, shorts[i]));
            in.addView(Ui.text(this, getString(R.string.helper_more) + " ›", 18, Ui.PRIMARY, true));
            View card = Ui.cardWith(this, Ui.WHITE, in);
            card.setOnClickListener(v -> startActivity(new Intent(this, ServiceDetailActivity.class).putExtra("service", idx)));
            add(p, card, 12);
        }

        add(p, Ui.secondary(this, "📖 " + getString(R.string.helper_glossary), v -> glossary()), 16);
        add(p, Ui.sub(this, getString(R.string.helper_source)), 16);

        // 底部固定：撥打 1966
        LinearLayout bottom = Ui.vbox(this);
        bottom.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        bottom.addView(Ui.primary(this, "📞 " + getString(R.string.call_1966), v -> dial1966(this)), Ui.matchWrap());
        LinearLayout wrap = Ui.vbox(this);
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(p);
        wrap.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        wrap.addView(bottom, Ui.matchWrap());
        setScreen(top, wrap, NAV_HELPER, false);
    }

    private void renderLocked() {
        LinearLayout p = page();
        p.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView icon = Ui.text(this, "🔒", 64, Ui.TEXT, false);
        icon.setGravity(Gravity.CENTER);
        add(p, icon, 60);
        TextView t = Ui.h2(this, getString(R.string.lock_locked));
        t.setGravity(Gravity.CENTER);
        add(p, t, 12);
        add(p, Ui.primary(this, getString(R.string.lock_unlock), v -> PrivateLock.prompt(this, this::render)), 24);
        setScreen(topBar(getString(R.string.helper_title), false), p, NAV_HELPER, true);
        if (!autoPrompted) {
            autoPrompted = true;
            root.post(() -> PrivateLock.prompt(this, this::render));
        }
    }

    private void glossary() {
        String[] terms = getResources().getStringArray(R.array.glossary_terms);
        String[] defs = getResources().getStringArray(R.array.glossary_defs);
        LinearLayout l = Ui.vbox(this);
        l.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        for (int i = 0; i < terms.length; i++) {
            final int k = i;
            LinearLayout row = Ui.hbox(this);
            LinearLayout txt = Ui.vbox(this);
            txt.addView(Ui.text(this, terms[i], 20, Ui.PRIMARY, true));
            txt.addView(Ui.body(this, defs[i]));
            row.addView(txt, Ui.weight(1));
            row.addView(Ui.speaker(this, v -> speak(terms[k] + "。" + defs[k])));
            l.addView(row, Ui.withMargins(Ui.matchWrap(), this, 0, 10, 0, 0));
        }
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(l);
        new MaterialAlertDialogBuilder(this).setTitle("📖 " + getString(R.string.helper_glossary))
                .setView(sv).setPositiveButton(R.string.ok, null).show();
    }

    /** 「我適合哪些服務？」點選式問答，只給參考方向，不判定資格（FR-06-7）。 */
    private void quiz() {
        String[] qs = getResources().getStringArray(R.array.quiz_questions);
        boolean[] yes = new boolean[qs.length];
        askQuestion(qs, yes, 0);
    }

    private void askQuestion(String[] qs, boolean[] yes, int i) {
        if (i >= qs.length) {
            quizResult(yes);
            return;
        }
        LinearLayout l = Ui.vbox(this);
        l.setPadding(Ui.dp(this, 24), Ui.dp(this, 8), Ui.dp(this, 24), 0);
        LinearLayout row = Ui.hbox(this);
        row.addView(Ui.text(this, qs[i], 21, Ui.TEXT, true), Ui.weight(1));
        row.addView(Ui.speaker(this, v -> speak(qs[i])));
        l.addView(row);
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.quiz_progress, i + 1, qs.length))
                .setView(l)
                .setPositiveButton(R.string.yes, (d, w) -> {
                    yes[i] = true;
                    askQuestion(qs, yes, i + 1);
                })
                .setNegativeButton(R.string.no, (d, w) -> askQuestion(qs, yes, i + 1))
                .setNeutralButton(R.string.cancel, null)
                .show();
    }

    private void quizResult(boolean[] yes) {
        String[] names = getResources().getStringArray(R.array.service_names);
        List<Integer> picks = new ArrayList<>();
        for (int i = 0; i < yes.length && i < names.length; i++) if (yes[i]) picks.add(i);
        StringBuilder sb = new StringBuilder();
        if (picks.isEmpty()) sb.append(getString(R.string.quiz_none));
        else {
            sb.append(getString(R.string.quiz_result_intro)).append("\n\n");
            for (int k : picks) sb.append(SERVICE_ICONS[k]).append(" ").append(names[k]).append("\n");
        }
        sb.append("\n").append(getString(R.string.quiz_disclaimer));
        String msg = sb.toString();
        LinearLayout l = Ui.vbox(this);
        l.setPadding(Ui.dp(this, 24), Ui.dp(this, 8), Ui.dp(this, 24), 0);
        l.addView(Ui.body(this, msg));
        MaterialAlertDialogBuilder b = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.quiz_result_title)
                .setView(l)
                .setPositiveButton(R.string.ok, null)
                .setNeutralButton("🔊", (d, w) -> speak(msg));
        if (!picks.isEmpty()) {
            int first = picks.get(0);
            b.setNegativeButton(R.string.helper_more, (d, w) ->
                    startActivity(new Intent(this, ServiceDetailActivity.class).putExtra("service", first)));
        }
        b.show();
    }
}
